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

@JsonClass(generateAdapter = true)
data class EncryptedVaultEnvelope(
  val magic: String = "KRYPTON_VAULT_AES256",
  val version: Int = 2,
  val kdfAlgorithm: String = "PBKDF2WithHmacSHA256",
  val cipherAlgorithm: String = "AES/GCM/NoPadding",
  val dataIvBase64: String,
  val imeiSlot: WrappedKeySlot,
  val recoverySlot: WrappedKeySlot? = null,
  val hasSecondaryPin: Boolean = false,
  val accountCountHint: Int = 0,
  val updatedAt: Long = System.currentTimeMillis(),
  val ciphertextBase64: String,
)

enum class ImeiAcquisitionMode {
  AUTO_READ_AVAILABLE,
  AUTO_READ_NEEDS_PERMISSION,
  MANUAL_VERIFICATION_ANDROID_10_PLUS,
}

enum class AutoLockDuration(val label: String, val seconds: Int) {
  THIRTY_SECONDS("30 seconds", 30),
  ONE_MINUTE("1 minute", 60),
  FIVE_MINUTES("5 minutes", 300),
  NEVER("Manual only", -1),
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
  val autoLockDuration: AutoLockDuration = AutoLockDuration.ONE_MINUTE,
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
    val imeiMode: ImeiAcquisitionMode,
    val detectedImei: String? = null,
    val isCreatingNew: Boolean,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
  ) : VaultSessionState

  data class NeedsDeviceMigration(
    val folderInfo: VaultFolderInfo,
    val recoveredAccounts: List<AccountEntry>,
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
