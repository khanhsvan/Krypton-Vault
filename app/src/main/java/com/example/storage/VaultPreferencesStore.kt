package com.example.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.SecuritySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.vaultPrefsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "krypton_vault_prefs")

class VaultPreferencesStore(private val context: Context) {
  private object Keys {
    val TREE_URI = stringPreferencesKey("saf_tree_uri")
    val AUTO_LOCK = stringPreferencesKey("auto_lock_duration")
    val LOCK_ON_BACKGROUND = booleanPreferencesKey("lock_on_background")
    val SCREENSHOT_SHIELD = booleanPreferencesKey("screenshot_shield_v2")
    val THEME_MODE = stringPreferencesKey("theme_mode")
  }

  val securitySettingsFlow: Flow<SecuritySettings> =
    context.vaultPrefsDataStore.data.map { prefs ->
      val lockName = prefs[Keys.AUTO_LOCK] ?: AutoLockDuration.ONE_MINUTE.name
      val duration =
        AutoLockDuration.entries.firstOrNull { it.name == lockName } ?: AutoLockDuration.ONE_MINUTE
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
