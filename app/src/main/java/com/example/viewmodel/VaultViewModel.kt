package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.AesVaultCryptoEngine
import com.example.crypto.ImeiValidator
import com.example.crypto.PasswordGenerator
import com.example.crypto.PasswordOptions
import com.example.crypto.PasswordStrength
import com.example.crypto.VaultAuthenticationException
import com.example.crypto.VaultCredentials
import com.example.device.DeviceImeiProvider
import com.example.model.AccountCategory
import com.example.model.AccountEntry
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.EncryptedVaultEnvelope
import com.example.model.SecuritySettings
import com.example.model.VaultFolderInfo
import com.example.model.VaultSessionState
import com.example.model.VaultTab
import com.example.storage.SafVaultStore
import com.example.storage.VaultPreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GeneratorUiState(
  val options: PasswordOptions = PasswordOptions(),
  val generatedPassword: String = PasswordGenerator.generate(PasswordOptions()),
  val entropyBits: Double = 0.0,
  val strength: PasswordStrength = PasswordStrength.FORTRESS,
) {
  companion object {
    fun from(options: PasswordOptions, password: String = PasswordGenerator.generate(options)):
      GeneratorUiState {
      return GeneratorUiState(
        options = options,
        generatedPassword = password,
        entropyBits = PasswordGenerator.estimateEntropyBits(password),
        strength = PasswordGenerator.evaluateStrength(password),
      )
    }
  }
}

class VaultViewModel(
  private val cryptoEngine: AesVaultCryptoEngine,
  private val safStore: SafVaultStore,
  private val prefsStore: VaultPreferencesStore,
  private val imeiProvider: DeviceImeiProvider,
) : ViewModel() {

  private val _sessionState = MutableStateFlow<VaultSessionState>(VaultSessionState.Loading)
  val sessionState: StateFlow<VaultSessionState> = _sessionState.asStateFlow()

  val securitySettings: StateFlow<SecuritySettings> =
    prefsStore.securitySettingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = SecuritySettings(),
    )

  private val _generatorState =
    MutableStateFlow(GeneratorUiState.from(PasswordOptions()))
  val generatorState: StateFlow<GeneratorUiState> = _generatorState.asStateFlow()

  // Active 256-bit DEK and envelope template held strictly in memory while unlocked
  private var activeDek: ByteArray? = null
  private var activeEnvelope: EncryptedVaultEnvelope? = null
  private var autoLockJob: Job? = null

  init {
    initializeVault()
  }

  fun initializeVault() {
    viewModelScope.launch {
      _sessionState.value = VaultSessionState.Loading
      val uriStr = prefsStore.getPersistedTreeUri()
      if (uriStr.isNullOrBlank()) {
        _sessionState.value = VaultSessionState.NeedsFolderSetup()
        return@launch
      }
      val uri = Uri.parse(uriStr)
      if (!safStore.hasPersistedPermission(uri)) {
        prefsStore.setPersistedTreeUri(null)
        _sessionState.value =
          VaultSessionState.NeedsFolderSetup(
            errorMessage = "SD card folder permission expired. Please select your vault folder again."
          )
        return@launch
      }
      inspectAndEnterLockedState(uri)
    }
  }

  fun onSdFolderSelected(treeUri: Uri) {
    viewModelScope.launch {
      try {
        safStore.persistTreePermission(treeUri)
        val current = _sessionState.value
        val dek = activeDek
        val template = activeEnvelope
        if (current is VaultSessionState.Unlocked && dek != null && template != null) {
          val envelope =
            withContext(Dispatchers.Default) {
              cryptoEngine.reEncryptPayloadWithDek(current.accounts, dek, template)
            }
          val newFolderInfo = safStore.writeEnvelope(treeUri, envelope)
          activeEnvelope = envelope
          prefsStore.setPersistedTreeUri(treeUri.toString())
          _sessionState.value =
            current.copy(
              folderInfo = newFolderInfo,
              lastSavedAt = System.currentTimeMillis(),
              statusBanner = "Vault migrated & encrypted on ${newFolderInfo.displayLabel}",
            )
          recordUserInteraction()
        } else {
          prefsStore.setPersistedTreeUri(treeUri.toString())
          inspectAndEnterLockedState(treeUri)
        }
      } catch (e: Exception) {
        _sessionState.value =
          VaultSessionState.NeedsFolderSetup(
            errorMessage = "Could not access selected folder: ${e.message ?: "Unknown error"}"
          )
      }
    }
  }

  fun refreshImeiProbe() {
    val probe = imeiProvider.probeDeviceImei()
    when (val current = _sessionState.value) {
      is VaultSessionState.Locked -> {
        _sessionState.value =
          current.copy(imeiMode = probe.mode, detectedImei = probe.autoReadImei, errorMessage = null)
      }
      is VaultSessionState.NeedsDeviceMigration -> {
        _sessionState.value =
          current.copy(imeiMode = probe.mode, detectedImei = probe.autoReadImei, errorMessage = null)
      }
      else -> Unit
    }
  }

  fun createNewVault(
    imeiInput: String,
    secondaryPinInput: String?,
    recoveryPinInput: String,
  ) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    val normalizedImei = ImeiValidator.normalize(imeiInput)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      _sessionState.value =
        current.copy(
          errorMessage = "Enter a valid 15-digit IMEI (dial *#06# to verify your device IMEI)."
        )
      return
    }
    val cleanRecoveryPin = recoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      _sessionState.value =
        current.copy(
          errorMessage = "Recovery PIN must be at least 6 characters for new-device recovery."
        )
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val initialAccounts = emptyList<AccountEntry>()
        val (envelope, dek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = initialAccounts,
              credentials =
                VaultCredentials(
                  imei = normalizedImei,
                  secondaryPin = secondaryPinInput,
                  recoveryPin = cleanRecoveryPin,
                ),
            )
          }
        val updatedFolder = safStore.writeEnvelope(treeUri, envelope)
        enterUnlockedState(updatedFolder, initialAccounts, dek, envelope)
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = "Failed to initialize SD card vault: ${e.message ?: "Unknown error"}",
          )
      }
    }
  }

  fun unlockWithImei(imeiInput: String, secondaryPinInput: String?) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    val normalizedImei = ImeiValidator.normalize(imeiInput)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      _sessionState.value =
        current.copy(
          errorMessage = "Enter a valid 15-digit IMEI (dial *#06# to check your device IMEI)."
        )
      return
    }

    val cleanPin = secondaryPinInput?.trim()?.takeIf { it.isNotEmpty() }
    if (current.folderInfo.existingEnvelope?.hasSecondaryPin == true && cleanPin == null) {
      _sessionState.value =
        current.copy(errorMessage = "Master PIN is required alongside your device IMEI.")
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val envelope = safStore.readEnvelope(treeUri)
        val session =
          withContext(Dispatchers.Default) {
            cryptoEngine.decryptWithImei(envelope, normalizedImei, cleanPin)
          }
        enterUnlockedState(current.folderInfo, session.accounts, session.dekBytes, envelope)
      } catch (e: VaultAuthenticationException) {
        _sessionState.value =
          current.copy(isBusy = false, errorMessage = e.message ?: "IMEI authentication failed.")
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = "SD card vault error: ${e.message ?: "Unable to read file."}",
          )
      }
    }
  }

  /**
   * Unlocks an existing SD card vault on a new device (or after reinstall) using the Recovery PIN,
   * then routes into NeedsDeviceMigration so the user binds the new device IMEI and updates all security.
   */
  fun recoverWithPinForNewDevice(recoveryPinInput: String) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    val cleanPin = recoveryPinInput.trim()
    if (cleanPin.length < 6) {
      _sessionState.value =
        current.copy(errorMessage = "Enter your 6+ character Recovery PIN to recover accounts.")
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val envelope = safStore.readEnvelope(treeUri)
        val recoveredAccounts =
          withContext(Dispatchers.Default) {
            cryptoEngine.decryptWithRecoveryPin(envelope, cleanPin)
          }
        val probe = imeiProvider.probeDeviceImei()
        _sessionState.value =
          VaultSessionState.NeedsDeviceMigration(
            folderInfo = current.folderInfo,
            recoveredAccounts = recoveredAccounts,
            imeiMode = probe.mode,
            detectedImei = probe.autoReadImei,
          )
      } catch (e: VaultAuthenticationException) {
        _sessionState.value =
          current.copy(isBusy = false, errorMessage = e.message ?: "Recovery PIN rejected.")
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = "Recovery failed: ${e.message ?: "Unable to read SD card vault."}",
          )
      }
    }
  }

  /**
   * Completes cross-device migration after Recovery PIN unlock: generates a brand-new 256-bit DEK,
   * binds the new device IMEI, sets the updated Recovery PIN & optional local Master PIN,
   * applies updated auto-lock preferences, and writes the re-keyed vault back to SD card.
   */
  fun completeDeviceMigration(
    newImeiInput: String,
    newRecoveryPinInput: String,
    newSecondaryPinInput: String?,
    autoLockDuration: AutoLockDuration,
    lockOnBackground: Boolean,
  ) {
    val current = _sessionState.value as? VaultSessionState.NeedsDeviceMigration ?: return
    val normalizedImei = ImeiValidator.normalize(newImeiInput)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      _sessionState.value =
        current.copy(errorMessage = "Enter a valid 15-digit IMEI for this new device (*#06#).")
      return
    }
    val cleanRecoveryPin = newRecoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      _sessionState.value =
        current.copy(errorMessage = "Updated Recovery PIN must be at least 6 characters.")
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        prefsStore.updateAutoLock(autoLockDuration)
        prefsStore.updateLockOnBackground(lockOnBackground)

        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val (newEnvelope, newDek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = current.recoveredAccounts,
              credentials =
                VaultCredentials(
                  imei = normalizedImei,
                  secondaryPin = newSecondaryPinInput,
                  recoveryPin = cleanRecoveryPin,
                ),
            )
          }
        val updatedFolder = safStore.writeEnvelope(treeUri, newEnvelope)
        enterUnlockedState(
          folderInfo = updatedFolder,
          accounts = current.recoveredAccounts,
          dek = newDek,
          envelope = newEnvelope,
          initialBanner =
            "Recovered ${current.recoveredAccounts.size} accounts & re-encrypted for new device",
        )
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = "Failed to re-key vault: ${e.message ?: "Unknown error"}",
          )
      }
    }
  }

  /**
   * Rotates the underlying 256-bit AES vault key and updates IMEI, Recovery PIN, and optional
   * Master PIN from Security Settings while unlocked.
   */
  fun rotateSecurityCredentials(
    newImeiInput: String,
    newRecoveryPinInput: String,
    newSecondaryPinInput: String?,
    onResult: (success: Boolean, message: String) -> Unit,
  ) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val normalizedImei = ImeiValidator.normalize(newImeiInput)
    if (!ImeiValidator.isValidImei(normalizedImei)) {
      onResult(false, "Enter a valid 15-digit Luhn IMEI.")
      return
    }
    val cleanRecoveryPin = newRecoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      onResult(false, "Recovery PIN must be at least 6 characters.")
      return
    }

    viewModelScope.launch {
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val (newEnvelope, newDek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = current.accounts,
              credentials =
                VaultCredentials(
                  imei = normalizedImei,
                  secondaryPin = newSecondaryPinInput,
                  recoveryPin = cleanRecoveryPin,
                ),
            )
          }
        val updatedFolder = safStore.writeEnvelope(treeUri, newEnvelope)
        activeDek?.fill(0)
        activeDek = newDek
        activeEnvelope = newEnvelope

        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: current
        _sessionState.value =
          latest.copy(
            folderInfo = updatedFolder,
            lastSavedAt = System.currentTimeMillis(),
            statusBanner = "AES-256 vault key & security credentials rotated on SD card",
          )
        recordUserInteraction()
        onResult(true, "Security credentials updated and SD card vault re-keyed.")
      } catch (e: Exception) {
        onResult(false, "Failed to update security: ${e.message ?: "Unknown error"}")
      }
    }
  }

  fun cancelMigrationAndLock() {
    val current = _sessionState.value as? VaultSessionState.NeedsDeviceMigration ?: return
    val probe = imeiProvider.probeDeviceImei()
    _sessionState.value =
      VaultSessionState.Locked(
        folderInfo = current.folderInfo,
        imeiMode = probe.mode,
        detectedImei = probe.autoReadImei,
        isCreatingNew = false,
      )
  }

  fun lockVault() {
    val current = _sessionState.value
    clearSessionSecrets()
    if (current is VaultSessionState.Unlocked) {
      val probe = imeiProvider.probeDeviceImei()
      _sessionState.value =
        VaultSessionState.Locked(
          folderInfo = current.folderInfo,
          imeiMode = probe.mode,
          detectedImei = probe.autoReadImei,
          isCreatingNew = !current.folderInfo.vaultExists,
        )
    }
  }

  fun onAppBackgrounded() {
    if (securitySettings.value.lockOnBackground && _sessionState.value is VaultSessionState.Unlocked) {
      lockVault()
    }
  }

  fun selectTab(tab: VaultTab) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    _sessionState.value = current.copy(activeTab = tab, statusBanner = null)
    recordUserInteraction()
  }

  fun selectCategory(category: AccountCategory?) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    _sessionState.value = current.copy(selectedCategory = category)
    recordUserInteraction()
  }

  fun updateSearchQuery(query: String) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    _sessionState.value = current.copy(searchQuery = query)
    recordUserInteraction()
  }

  fun clearStatusBanner() {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    _sessionState.value = current.copy(statusBanner = null)
  }

  fun saveAccount(entry: AccountEntry, isNew: Boolean) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val dek = activeDek ?: return
    val template = activeEnvelope ?: return
    val now = System.currentTimeMillis()
    val updatedEntry =
      if (isNew) entry.copy(createdAt = now, updatedAt = now) else entry.copy(updatedAt = now)

    val updatedList =
      if (isNew) {
        listOf(updatedEntry) + current.accounts
      } else {
        current.accounts.map { if (it.id == updatedEntry.id) updatedEntry else it }
      }

    persistUpdatedAccounts(
      current = current,
      updatedAccounts = updatedList,
      dek = dek,
      template = template,
      banner = if (isNew) "Encrypted & saved to SD card" else "Account updated on SD card",
    )
  }

  fun deleteAccount(accountId: String) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val dek = activeDek ?: return
    val template = activeEnvelope ?: return
    val updatedList = current.accounts.filterNot { it.id == accountId }

    persistUpdatedAccounts(
      current = current,
      updatedAccounts = updatedList,
      dek = dek,
      template = template,
      banner = "Account removed & SD card vault re-encrypted",
    )
  }

  fun exportVaultCopy(destinationUri: Uri) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val dek = activeDek ?: return
    val template = activeEnvelope ?: return
    viewModelScope.launch {
      try {
        val envelope =
          withContext(Dispatchers.Default) {
            cryptoEngine.reEncryptPayloadWithDek(current.accounts, dek, template)
          }
        safStore.exportEnvelopeToUri(destinationUri, envelope)
        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: return@launch
        _sessionState.value = latest.copy(statusBanner = "Encrypted AES-256 backup exported")
      } catch (e: Exception) {
        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: return@launch
        _sessionState.value = latest.copy(statusBanner = "Export failed: ${e.message}")
      }
    }
  }

  fun updateGeneratorOptions(options: PasswordOptions) {
    _generatorState.value = GeneratorUiState.from(options)
    recordUserInteraction()
  }

  fun regeneratePassword() {
    val opts = _generatorState.value.options
    _generatorState.value = GeneratorUiState.from(opts)
    recordUserInteraction()
  }

  fun updateAutoLockDuration(duration: AutoLockDuration) {
    viewModelScope.launch {
      prefsStore.updateAutoLock(duration)
      val current = _sessionState.value as? VaultSessionState.Unlocked
      if (current != null) {
        _sessionState.value = current.copy(autoLockSecondsRemaining = duration.seconds)
        restartAutoLockTimer(duration)
      }
    }
  }

  fun updateLockOnBackground(enabled: Boolean) {
    viewModelScope.launch { prefsStore.updateLockOnBackground(enabled) }
  }

  fun updateScreenshotShield(enabled: Boolean) {
    viewModelScope.launch { prefsStore.updateScreenshotShield(enabled) }
  }

  fun updateThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { prefsStore.updateThemeMode(mode) }
  }

  fun cycleThemeMode() {
    val entries = AppThemeMode.entries
    val next = entries[(securitySettings.value.themeMode.ordinal + 1) % entries.size]
    updateThemeMode(next)
  }

  fun recordUserInteraction() {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val duration = securitySettings.value.autoLockDuration
    if (duration != AutoLockDuration.NEVER) {
      _sessionState.value = current.copy(autoLockSecondsRemaining = duration.seconds)
      restartAutoLockTimer(duration)
    }
  }

  private fun persistUpdatedAccounts(
    current: VaultSessionState.Unlocked,
    updatedAccounts: List<AccountEntry>,
    dek: ByteArray,
    template: EncryptedVaultEnvelope,
    banner: String,
  ) {
    viewModelScope.launch {
      _sessionState.value = current.copy(isSaving = true)
      try {
        val envelope =
          withContext(Dispatchers.Default) {
            cryptoEngine.reEncryptPayloadWithDek(updatedAccounts, dek, template)
          }
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val updatedFolder = safStore.writeEnvelope(treeUri, envelope)
        activeEnvelope = envelope
        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: current
        _sessionState.value =
          latest.copy(
            folderInfo = updatedFolder,
            accounts = updatedAccounts,
            isSaving = false,
            lastSavedAt = System.currentTimeMillis(),
            statusBanner = banner,
          )
        recordUserInteraction()
      } catch (e: Exception) {
        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: current
        _sessionState.value =
          latest.copy(
            isSaving = false,
            statusBanner = "SD card write failed: ${e.message ?: "Check storage access"}",
          )
      }
    }
  }

  private suspend fun inspectAndEnterLockedState(treeUri: Uri) {
    try {
      val info = safStore.inspectFolder(treeUri)
      val probe = imeiProvider.probeDeviceImei()
      _sessionState.value =
        VaultSessionState.Locked(
          folderInfo = info,
          imeiMode = probe.mode,
          detectedImei = probe.autoReadImei,
          isCreatingNew = !info.vaultExists,
        )
    } catch (e: Exception) {
      _sessionState.value =
        VaultSessionState.NeedsFolderSetup(
          errorMessage = "Unable to inspect SD card folder: ${e.message ?: "Unknown error"}"
        )
    }
  }

  private fun enterUnlockedState(
    folderInfo: VaultFolderInfo,
    accounts: List<AccountEntry>,
    dek: ByteArray,
    envelope: EncryptedVaultEnvelope,
    initialBanner: String? = null,
  ) {
    activeDek?.fill(0)
    activeDek = dek
    activeEnvelope = envelope
    val duration = securitySettings.value.autoLockDuration
    _sessionState.value =
      VaultSessionState.Unlocked(
        folderInfo = folderInfo,
        accounts = accounts,
        autoLockSecondsRemaining = duration.seconds,
        lastSavedAt = envelope.updatedAt,
        statusBanner = initialBanner,
      )
    restartAutoLockTimer(duration)
  }

  private fun restartAutoLockTimer(duration: AutoLockDuration) {
    autoLockJob?.cancel()
    if (duration == AutoLockDuration.NEVER) return
    autoLockJob =
      viewModelScope.launch {
        var remaining = duration.seconds
        while (remaining > 0) {
          delay(1_000L)
          remaining -= 1
          val current = _sessionState.value as? VaultSessionState.Unlocked ?: return@launch
          _sessionState.value = current.copy(autoLockSecondsRemaining = remaining)
        }
        lockVault()
      }
  }

  private fun clearSessionSecrets() {
    autoLockJob?.cancel()
    autoLockJob = null
    activeDek?.fill(0)
    activeDek = null
    activeEnvelope = null
  }

  override fun onCleared() {
    clearSessionSecrets()
    super.onCleared()
  }
}
