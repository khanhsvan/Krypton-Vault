package com.example.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class AccountCategory(val label: String) {
  BANKING("Banking"),
  SOCIAL("Social"),
  WORK("Work"),
  CLOUD("Cloud & Dev"),
  SHOPPING("Shopping"),
  PERSONAL("Personal"),
}

@JsonClass(generateAdapter = true)
data class AccountEntry(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val category: AccountCategory = AccountCategory.PERSONAL,
  val username: String,
  val password: String,
  val website: String = "",
  val notes: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class VaultPayload(
  val accounts: List<AccountEntry> = emptyList(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@JsonClass(generateAdapter = true)
data class WrappedKeySlot(
  val saltBase64: String,
  val ivBase64: String,
  val wrappedKeyBase64: String,
  val kdfIterations: Int = 310_000,
)

enum class DeviceBindingType(val label: String) {
  IMEI("Device IMEI (< Android 10)"),
  ANDROID_KEYSTORE("Hardware Keystore (Android 10+)"),
}

@JsonClass(generateAdapter = true)
data class EncryptedVaultEnvelope(
  val magic: String = "KRYPTON_VAULT_AES256",
  val version: Int = 2,
  val kdfAlgorithm: String = "PBKDF2WithHmacSHA256",
  val cipherAlgorithm: String = "AES/GCM/NoPadding",
  val deviceBindingType: DeviceBindingType = DeviceBindingType.IMEI,
  val dataIvBase64: String,
  val imeiSlot: WrappedKeySlot,
  val recoverySlot: WrappedKeySlot? = null,
  val hasSecondaryPin: Boolean = false,
  val accountCountHint: Int = 0,
  val updatedAt: Long = System.currentTimeMillis(),
  val ciphertextBase64: String,
)

enum class ImeiAcquisitionMode {
  ANDROID_KEYSTORE_HARDWARE,
  AUTO_READ_AVAILABLE,
  AUTO_READ_NEEDS_PERMISSION,
  MANUAL_VERIFICATION_FALLBACK,
}

enum class AutoLockDuration(val label: String, val seconds: Int) {
  ONE_MINUTE("1 min", 60),
  THREE_MINUTES("3 min", 180),
  FIVE_MINUTES("5 min", 300),
  TEN_MINUTES("10 min", 600),
  FIFTEEN_MINUTES("15 min", 900),
}

enum class VaultTab {
  VAULT,
  GENERATOR,
  SECURITY,
}

data class VaultFolderInfo(
  val treeUriString: String,
  val displayLabel: String,
  val vaultExists: Boolean,
  val existingEnvelope: EncryptedVaultEnvelope? = null,
  val fileSizeBytes: Long = 0L,
)

enum class AppThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

data class SecuritySettings(
  val autoLockDuration: AutoLockDuration = AutoLockDuration.FIVE_MINUTES,
  val lockOnBackground: Boolean = true,
  val screenshotShieldEnabled: Boolean = false,
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
)

sealed interface VaultSessionState {
  data object Loading : VaultSessionState

  data class NeedsFolderSetup(
    val errorMessage: String? = null,
  ) : VaultSessionState

  data class Locked(
    val folderInfo: VaultFolderInfo,
    val preferredBindingType: DeviceBindingType,
    val hasLocalKeystoreToken: Boolean,
    val imeiMode: ImeiAcquisitionMode,
    val detectedImei: String? = null,
    val isCreatingNew: Boolean,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val failedAttempts: Int = 0,
    val lockoutSecondsRemaining: Int = 0,
  ) : VaultSessionState

  data class NeedsDeviceMigration(
    val folderInfo: VaultFolderInfo,
    val recoveredAccounts: List<AccountEntry>,
    val targetBindingType: DeviceBindingType,
    val imeiMode: ImeiAcquisitionMode,
    val detectedImei: String? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
  ) : VaultSessionState

  data class Unlocked(
    val folderInfo: VaultFolderInfo,
    val accounts: List<AccountEntry>,
    val selectedCategory: AccountCategory? = null,
    val searchQuery: String = "",
    val autoLockSecondsRemaining: Int,
    val lastSavedAt: Long,
    val activeTab: VaultTab = VaultTab.VAULT,
    val isSaving: Boolean = false,
    val statusBanner: String? = null,
  ) : VaultSessionState
}
