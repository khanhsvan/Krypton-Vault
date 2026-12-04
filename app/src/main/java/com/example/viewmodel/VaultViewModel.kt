package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.crypto.AesVaultCryptoEngine
import com.example.crypto.DeviceBindingCredential
import com.example.crypto.HardwareDeviceKeyManager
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
import com.example.model.DeviceBindingType
import com.example.model.EncryptedVaultEnvelope
import com.example.model.SecuritySettings
import com.example.model.VaultFolderInfo
import com.example.model.VaultSessionState
import com.example.model.VaultTab
import com.example.storage.SafVaultStore
import com.example.storage.VaultPreferencesStore
import com.example.util.AppLocaleHelper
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
  private val appContext: Context,
  private val cryptoEngine: AesVaultCryptoEngine,
  private val safStore: SafVaultStore,
  private val prefsStore: VaultPreferencesStore,
  private val imeiProvider: DeviceImeiProvider,
  private val hardwareKeyManager: HardwareDeviceKeyManager,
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

  private val _lockEventCounter = MutableStateFlow(0L)
  val lockEventCounter: StateFlow<Long> = _lockEventCounter.asStateFlow()

  // Active 256-bit DEK and envelope template held strictly in memory while unlocked
  private var activeDek: ByteArray? = null
  private var activeEnvelope: EncryptedVaultEnvelope? = null
  private var autoLockJob: Job? = null
  private var lockoutJob: Job? = null

  init {
    initializeVault()
  }

  private fun str(@StringRes resId: Int, vararg args: Any): String =
    AppLocaleHelper.wrapContext(appContext).getString(resId, *args)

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
            errorMessage = str(R.string.msg_folder_expired)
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
              statusBanner = str(R.string.msg_vault_migrated, newFolderInfo.displayLabel),
            )
          recordUserInteraction()
        } else {
          prefsStore.setPersistedTreeUri(treeUri.toString())
          inspectAndEnterLockedState(treeUri)
        }
      } catch (e: Exception) {
        _sessionState.value =
          VaultSessionState.NeedsFolderSetup(
            errorMessage = str(R.string.msg_folder_access_error, e.message ?: "Unknown")
          )
      }
    }
  }

  fun refreshImeiProbe() {
    val probe = imeiProvider.probeDeviceImei()
    when (val current = _sessionState.value) {
      is VaultSessionState.Locked -> {
        _sessionState.value =
          current.copy(
            preferredBindingType = probe.preferredBindingType,
            imeiMode = probe.mode,
            detectedImei = probe.autoReadImei,
            errorMessage = null,
          )
      }
      is VaultSessionState.NeedsDeviceMigration -> {
        _sessionState.value =
          current.copy(
            targetBindingType = probe.preferredBindingType,
            imeiMode = probe.mode,
            detectedImei = probe.autoReadImei,
            errorMessage = null,
          )
      }
      else -> Unit
    }
  }

  fun createNewVault(
    imeiInput: String,
    ownerPinInput: String,
    recoveryPinInput: String,
  ) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    if (current.isBusy) return
    val useKeystore = current.preferredBindingType == DeviceBindingType.ANDROID_KEYSTORE
    val normalizedImei = ImeiValidator.normalize(imeiInput)
    if (!useKeystore && !ImeiValidator.isValidImei(normalizedImei)) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_invalid_imei))
      return
    }
    val cleanOwnerPin = ownerPinInput.trim()
    if (cleanOwnerPin.length < 4) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_owner_pin_short))
      return
    }
    val cleanRecoveryPin = recoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_recovery_pin_short))
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val initialAccounts = emptyList<AccountEntry>()
        val binding =
          if (useKeystore) {
            val secretHex = getOrCreateHardwareSecretHex(forceRotate = false)
            DeviceBindingCredential.HardwareKey(secretHex)
          } else {
            DeviceBindingCredential.Imei(normalizedImei)
          }

        val (envelope, dek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = initialAccounts,
              credentials =
                VaultCredentials(
                  binding = binding,
                  secondaryPin = cleanOwnerPin,
                  recoveryPin = cleanRecoveryPin,
                ),
            )
          }
        val updatedFolder = safStore.writeEnvelope(treeUri, envelope)
        prefsStore.clearFailedAttempts()
        enterUnlockedState(updatedFolder, initialAccounts, dek, envelope)
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = str(R.string.msg_create_failed, e.message ?: "Unknown"),
          )
      }
    }
  }

  fun unlockVault(imeiInput: String, ownerPinInput: String?) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    if (current.isBusy) return
    if (current.lockoutSecondsRemaining > 0) {
      _sessionState.value =
        current.copy(
          errorMessage = str(R.string.msg_locked_out_wait, current.lockoutSecondsRemaining)
        )
      return
    }

    val existingBinding =
      current.folderInfo.existingEnvelope?.deviceBindingType ?: DeviceBindingType.IMEI
    val cleanPin = ownerPinInput?.trim()?.takeIf { it.isNotEmpty() }

    if (existingBinding == DeviceBindingType.ANDROID_KEYSTORE) {
      if (cleanPin == null) {
        _sessionState.value = current.copy(errorMessage = str(R.string.msg_owner_pin_required))
        return
      }
    } else {
      val normalizedImei = ImeiValidator.normalize(imeiInput)
      if (!ImeiValidator.isValidImei(normalizedImei)) {
        _sessionState.value = current.copy(errorMessage = str(R.string.msg_invalid_imei))
        return
      }
      if (current.folderInfo.existingEnvelope?.hasSecondaryPin == true && cleanPin == null) {
        _sessionState.value = current.copy(errorMessage = str(R.string.msg_owner_pin_required_imei))
        return
      }
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val envelope = safStore.readEnvelope(treeUri)
        val session =
          if (envelope.deviceBindingType == DeviceBindingType.ANDROID_KEYSTORE) {
            val sealedToken = prefsStore.getSealedHardwareToken()
            val secretHex =
              withContext(Dispatchers.Default) {
                hardwareKeyManager.unsealDeviceSecret(sealedToken)
              }
            if (secretHex == null) {
              _sessionState.value =
                current.copy(
                  isBusy = false,
                  hasLocalKeystoreToken = false,
                  errorMessage = str(R.string.msg_keystore_missing),
                )
              return@launch
            }
            withContext(Dispatchers.Default) {
              cryptoEngine.decryptWithHardwareKey(
                envelope = envelope,
                deviceSecretHex = secretHex,
                ownerPin = cleanPin.orEmpty(),
              )
            }
          } else {
            val normalizedImei = ImeiValidator.normalize(imeiInput)
            withContext(Dispatchers.Default) {
              cryptoEngine.decryptWithImei(envelope, normalizedImei, cleanPin)
            }
          }

        prefsStore.clearFailedAttempts()
        lockoutJob?.cancel()
        enterUnlockedState(current.folderInfo, session.accounts, session.dekBytes, envelope)
      } catch (_: VaultAuthenticationException) {
        handleAuthenticationFailure(current, str(R.string.msg_auth_failed))
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = str(R.string.msg_sd_read_error, e.message ?: "Unknown"),
          )
      }
    }
  }

  fun recoverWithPinForNewDevice(recoveryPinInput: String) {
    val current = _sessionState.value as? VaultSessionState.Locked ?: return
    if (current.isBusy) return
    if (current.lockoutSecondsRemaining > 0) {
      _sessionState.value =
        current.copy(
          errorMessage = str(R.string.msg_locked_out_wait, current.lockoutSecondsRemaining)
        )
      return
    }

    val cleanPin = recoveryPinInput.trim()
    if (cleanPin.length < 6) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_recovery_pin_enter))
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
        prefsStore.clearFailedAttempts()
        lockoutJob?.cancel()
        val probe = imeiProvider.probeDeviceImei()
        _sessionState.value =
          VaultSessionState.NeedsDeviceMigration(
            folderInfo = current.folderInfo,
            recoveredAccounts = recoveredAccounts,
            targetBindingType = probe.preferredBindingType,
            imeiMode = probe.mode,
            detectedImei = probe.autoReadImei,
          )
      } catch (_: VaultAuthenticationException) {
        handleAuthenticationFailure(current, str(R.string.msg_recovery_pin_rejected))
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = str(R.string.msg_recovery_failed, e.message ?: "Unknown"),
          )
      }
    }
  }

  fun completeDeviceMigration(
    newImeiInput: String,
    newRecoveryPinInput: String,
    newOwnerPinInput: String,
    autoLockDuration: AutoLockDuration,
    lockOnBackground: Boolean,
  ) {
    val current = _sessionState.value as? VaultSessionState.NeedsDeviceMigration ?: return
    if (current.isBusy) return
    val useKeystore = current.targetBindingType == DeviceBindingType.ANDROID_KEYSTORE
    val normalizedImei = ImeiValidator.normalize(newImeiInput)
    if (!useKeystore && !ImeiValidator.isValidImei(normalizedImei)) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_invalid_imei))
      return
    }
    val cleanOwnerPin = newOwnerPinInput.trim()
    if (cleanOwnerPin.length < 4) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_owner_pin_short))
      return
    }
    val cleanRecoveryPin = newRecoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      _sessionState.value = current.copy(errorMessage = str(R.string.msg_recovery_pin_short))
      return
    }

    viewModelScope.launch {
      _sessionState.value = current.copy(isBusy = true, errorMessage = null)
      try {
        prefsStore.updateAutoLock(autoLockDuration)
        prefsStore.updateLockOnBackground(lockOnBackground)

        val binding =
          if (useKeystore) {
            val secretHex = getOrCreateHardwareSecretHex(forceRotate = false)
            DeviceBindingCredential.HardwareKey(secretHex)
          } else {
            DeviceBindingCredential.Imei(normalizedImei)
          }

        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val (newEnvelope, newDek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = current.recoveredAccounts,
              credentials =
                VaultCredentials(
                  binding = binding,
                  secondaryPin = cleanOwnerPin,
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
          initialBanner = str(R.string.msg_migration_success, current.recoveredAccounts.size),
        )
      } catch (e: Exception) {
        _sessionState.value =
          current.copy(
            isBusy = false,
            errorMessage = str(R.string.msg_rekey_failed, e.message ?: "Unknown"),
          )
      }
    }
  }

  fun rotateSecurityCredentials(
    newImeiInput: String,
    newRecoveryPinInput: String,
    newOwnerPinInput: String,
    onResult: (success: Boolean, message: String) -> Unit,
  ) {
    val current = _sessionState.value as? VaultSessionState.Unlocked ?: return
    val probe = imeiProvider.probeDeviceImei()
    val useKeystore = probe.preferredBindingType == DeviceBindingType.ANDROID_KEYSTORE
    val normalizedImei = ImeiValidator.normalize(newImeiInput)
    if (!useKeystore && !ImeiValidator.isValidImei(normalizedImei)) {
      onResult(false, str(R.string.msg_invalid_imei))
      return
    }
    val cleanOwnerPin = newOwnerPinInput.trim()
    if (cleanOwnerPin.length < 4) {
      onResult(false, str(R.string.msg_owner_pin_short))
      return
    }
    val cleanRecoveryPin = newRecoveryPinInput.trim()
    if (cleanRecoveryPin.length < 6) {
      onResult(false, str(R.string.msg_recovery_pin_short))
      return
    }

    viewModelScope.launch {
      try {
        val binding =
          if (useKeystore) {
            val freshSecretHex = getOrCreateHardwareSecretHex(forceRotate = true)
            DeviceBindingCredential.HardwareKey(freshSecretHex)
          } else {
            DeviceBindingCredential.Imei(normalizedImei)
          }

        val treeUri = Uri.parse(current.folderInfo.treeUriString)
        val (newEnvelope, newDek) =
          withContext(Dispatchers.Default) {
            cryptoEngine.createEncryptedVault(
              accounts = current.accounts,
              credentials =
                VaultCredentials(
                  binding = binding,
                  secondaryPin = cleanOwnerPin,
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
            statusBanner = str(R.string.msg_rotate_success_banner),
          )
        recordUserInteraction()
        onResult(true, str(R.string.msg_rotate_success_result))
      } catch (e: Exception) {
        onResult(false, str(R.string.msg_rotate_failed, e.message ?: "Unknown"))
      }
    }
  }

  fun cancelMigrationAndLock() {
    val current = _sessionState.value as? VaultSessionState.NeedsDeviceMigration ?: return
    viewModelScope.launch {
      emitLockedState(current.folderInfo)
    }
  }

  fun lockVault() {
    val current = _sessionState.value
    clearSessionSecrets()
    _lockEventCounter.value = _lockEventCounter.value + 1L
    if (current is VaultSessionState.Unlocked) {
      viewModelScope.launch {
        emitLockedState(current.folderInfo)
      }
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
      banner = str(if (isNew) R.string.msg_account_saved else R.string.msg_account_updated),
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
      banner = str(R.string.msg_account_deleted),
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
        _sessionState.value = latest.copy(statusBanner = str(R.string.msg_export_success))
        recordUserInteraction()
      } catch (e: Exception) {
        val latest = _sessionState.value as? VaultSessionState.Unlocked ?: return@launch
        _sessionState.value =
          latest.copy(statusBanner = str(R.string.msg_export_failed, e.message ?: "Unknown"))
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
    _sessionState.value = current.copy(autoLockSecondsRemaining = duration.seconds)
    restartAutoLockTimer(duration)
  }

  private suspend fun getOrCreateHardwareSecretHex(forceRotate: Boolean): String {
    if (!forceRotate) {
      val existingToken = prefsStore.getSealedHardwareToken()
      val unsealed =
        withContext(Dispatchers.Default) {
          hardwareKeyManager.unsealDeviceSecret(existingToken)
        }
      if (unsealed != null) return unsealed
    }
    val (secretHex, sealedToken) =
      withContext(Dispatchers.Default) {
        hardwareKeyManager.createAndSealNewDeviceSecret()
      }
    prefsStore.saveSealedHardwareToken(sealedToken)
    return secretHex
  }

  private suspend fun hasValidLocalKeystoreToken(): Boolean {
    val existingToken = prefsStore.getSealedHardwareToken() ?: return false
    return withContext(Dispatchers.Default) {
      hardwareKeyManager.unsealDeviceSecret(existingToken) != null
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
            statusBanner = str(R.string.msg_sd_write_failed, e.message ?: "Unknown"),
          )
      }
    }
  }

  private suspend fun inspectAndEnterLockedState(treeUri: Uri) {
    try {
      val info = safStore.inspectFolder(treeUri)
      emitLockedState(info)
    } catch (e: Exception) {
      _sessionState.value =
        VaultSessionState.NeedsFolderSetup(
          errorMessage = str(R.string.msg_inspect_failed, e.message ?: "Unknown")
        )
    }
  }

  private suspend fun emitLockedState(info: VaultFolderInfo) {
    val probe = imeiProvider.probeDeviceImei()
    val hasToken =
      if (probe.preferredBindingType == DeviceBindingType.ANDROID_KEYSTORE) {
        hasValidLocalKeystoreToken()
      } else {
        false
      }
    val lockout = prefsStore.getLockoutRecord()
    val remaining = computeRemainingSeconds(lockout.lockoutUntilEpochMs)
    _sessionState.value =
      VaultSessionState.Locked(
        folderInfo = info,
        preferredBindingType = probe.preferredBindingType,
        hasLocalKeystoreToken = hasToken,
        imeiMode = probe.mode,
        detectedImei = probe.autoReadImei,
        isCreatingNew = !info.vaultExists,
        failedAttempts = lockout.failedAttempts,
        lockoutSecondsRemaining = remaining,
      )
    if (remaining > 0) {
      startLockoutTicker(remaining)
    }
  }

  private suspend fun handleAuthenticationFailure(
    current: VaultSessionState.Locked,
    baseMessage: String,
  ) {
    val updated = prefsStore.recordFailedAttempt()
    val remaining = computeRemainingSeconds(updated.lockoutUntilEpochMs)
    val errorText =
      if (remaining > 0) {
        str(R.string.msg_lockout_triggered, baseMessage, remaining)
      } else {
        str(R.string.msg_attempts_remaining, baseMessage, 3 - updated.failedAttempts)
      }
    _sessionState.value =
      current.copy(
        isBusy = false,
        errorMessage = errorText,
        failedAttempts = updated.failedAttempts,
        lockoutSecondsRemaining = remaining,
      )
    if (remaining > 0) {
      startLockoutTicker(remaining)
    }
  }

  private fun startLockoutTicker(initialSeconds: Int) {
    lockoutJob?.cancel()
    lockoutJob =
      viewModelScope.launch {
        var remaining = initialSeconds
        while (remaining > 0) {
          delay(1_000L)
          remaining -= 1
          val current = _sessionState.value as? VaultSessionState.Locked ?: return@launch
          _sessionState.value = current.copy(lockoutSecondsRemaining = remaining)
        }
        val current = _sessionState.value as? VaultSessionState.Locked ?: return@launch
        _sessionState.value = current.copy(lockoutSecondsRemaining = 0, errorMessage = null)
      }
  }

  private fun computeRemainingSeconds(lockoutUntilEpochMs: Long): Int {
    val diffMs = (lockoutUntilEpochMs - System.currentTimeMillis()).coerceAtMost(900_000L)
    return if (diffMs > 0L) ((diffMs + 999L) / 1_000L).toInt() else 0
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
    lockoutJob?.cancel()
    super.onCleared()
  }
}
