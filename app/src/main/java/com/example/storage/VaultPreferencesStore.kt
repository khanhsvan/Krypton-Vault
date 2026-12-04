package com.example.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.crypto.SealedHardwareToken
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.SecuritySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultPrefsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "krypton_vault_prefs")

data class LockoutRecord(
  val failedAttempts: Int = 0,
  val lockoutUntilEpochMs: Long = 0L,
)

class VaultPreferencesStore(private val context: Context) {
  private object Keys {
    val TREE_URI = stringPreferencesKey("saf_tree_uri")
    val AUTO_LOCK = stringPreferencesKey("auto_lock_duration_v2")
    val LOCK_ON_BACKGROUND = booleanPreferencesKey("lock_on_background")
    val SCREENSHOT_SHIELD = booleanPreferencesKey("screenshot_shield_v2")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val FAILED_ATTEMPTS = intPreferencesKey("failed_unlock_attempts")
    val LOCKOUT_UNTIL_MS = longPreferencesKey("lockout_until_epoch_ms")
    val HW_TOKEN_IV = stringPreferencesKey("hw_device_token_iv")
    val HW_TOKEN_CIPHERTEXT = stringPreferencesKey("hw_device_token_ciphertext")
  }

  val securitySettingsFlow: Flow<SecuritySettings> =
    context.vaultPrefsDataStore.data.map { prefs ->
      val lockName = prefs[Keys.AUTO_LOCK] ?: AutoLockDuration.FIVE_MINUTES.name
      val duration =
        AutoLockDuration.entries.firstOrNull { it.name == lockName }
          ?: AutoLockDuration.FIVE_MINUTES
      val themeName = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name
      val themeMode =
        AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM
      SecuritySettings(
        autoLockDuration = duration,
        lockOnBackground = prefs[Keys.LOCK_ON_BACKGROUND] ?: true,
        screenshotShieldEnabled = prefs[Keys.SCREENSHOT_SHIELD] ?: false,
        themeMode = themeMode,
      )
    }

  suspend fun getPersistedTreeUri(): String? =
    context.vaultPrefsDataStore.data.map { it[Keys.TREE_URI] }.first()

  suspend fun setPersistedTreeUri(uriString: String?) {
    context.vaultPrefsDataStore.edit { prefs ->
      if (uriString == null) {
        prefs.remove(Keys.TREE_URI)
      } else {
        prefs[Keys.TREE_URI] = uriString
      }
    }
  }

  suspend fun getSealedHardwareToken(): SealedHardwareToken? =
    context.vaultPrefsDataStore.data
      .map { prefs ->
        val iv = prefs[Keys.HW_TOKEN_IV]
        val ciphertext = prefs[Keys.HW_TOKEN_CIPHERTEXT]
        if (!iv.isNullOrBlank() && !ciphertext.isNullOrBlank()) {
          SealedHardwareToken(ivBase64 = iv, ciphertextBase64 = ciphertext)
        } else {
          null
        }
      }
      .first()

  suspend fun saveSealedHardwareToken(token: SealedHardwareToken) {
    context.vaultPrefsDataStore.edit { prefs ->
      prefs[Keys.HW_TOKEN_IV] = token.ivBase64
      prefs[Keys.HW_TOKEN_CIPHERTEXT] = token.ciphertextBase64
    }
  }

  suspend fun getLockoutRecord(): LockoutRecord =
    context.vaultPrefsDataStore.data
      .map { prefs ->
        LockoutRecord(
          failedAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
          lockoutUntilEpochMs = prefs[Keys.LOCKOUT_UNTIL_MS] ?: 0L,
        )
      }
      .first()

  suspend fun recordFailedAttempt(nowEpochMs: Long = System.currentTimeMillis()): LockoutRecord {
    var updated = LockoutRecord()
    context.vaultPrefsDataStore.edit { prefs ->
      val newCount = (prefs[Keys.FAILED_ATTEMPTS] ?: 0) + 1
      val cooldownMs =
        when {
          newCount < 3 -> 0L
          newCount == 3 -> 30_000L
          newCount == 4 -> 60_000L
          newCount == 5 -> 300_000L
          else -> 900_000L
        }
      val until = if (cooldownMs > 0L) nowEpochMs + cooldownMs else 0L
      prefs[Keys.FAILED_ATTEMPTS] = newCount
      prefs[Keys.LOCKOUT_UNTIL_MS] = until
      updated = LockoutRecord(failedAttempts = newCount, lockoutUntilEpochMs = until)
    }
    return updated
  }

  suspend fun clearFailedAttempts() {
    context.vaultPrefsDataStore.edit { prefs ->
      prefs[Keys.FAILED_ATTEMPTS] = 0
      prefs[Keys.LOCKOUT_UNTIL_MS] = 0L
    }
  }

  suspend fun updateAutoLock(duration: AutoLockDuration) {
    context.vaultPrefsDataStore.edit { it[Keys.AUTO_LOCK] = duration.name }
  }

  suspend fun updateLockOnBackground(enabled: Boolean) {
    context.vaultPrefsDataStore.edit { it[Keys.LOCK_ON_BACKGROUND] = enabled }
  }

  suspend fun updateScreenshotShield(enabled: Boolean) {
    context.vaultPrefsDataStore.edit { it[Keys.SCREENSHOT_SHIELD] = enabled }
  }

  suspend fun updateThemeMode(mode: AppThemeMode) {
    context.vaultPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }
}
