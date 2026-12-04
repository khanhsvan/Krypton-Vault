package com.example.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val tag: String?) {
  SYSTEM(null),
  ENGLISH("en"),
  VIETNAMESE("vi"),
  ;

  companion object {
    fun fromTag(tag: String?): AppLanguage =
      entries.firstOrNull { it.tag == tag } ?: SYSTEM
  }
}

object AppLocaleHelper {
  private const val PREFS_NAME = "krypton_locale_prefs"
  private const val KEY_LANGUAGE_TAG = "selected_language_tag"

  fun getSelectedLanguage(context: Context): AppLanguage {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val saved = prefs.getString(KEY_LANGUAGE_TAG, null)
    return AppLanguage.fromTag(saved)
  }

  fun setSelectedLanguage(context: Context, language: AppLanguage) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().apply {
      if (language.tag == null) {
        remove(KEY_LANGUAGE_TAG)
      } else {
        putString(KEY_LANGUAGE_TAG, language.tag)
      }
    }.commit()
  }

  fun wrapContext(base: Context): Context {
    val selected = getSelectedLanguage(base)
    val targetLocale =
      if (selected.tag != null) {
        Locale.forLanguageTag(selected.tag)
      } else {
        Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
      }
    Locale.setDefault(targetLocale)
    val config = Configuration(base.resources.configuration)
    config.setLocale(targetLocale)
    config.setLocales(LocaleList(targetLocale))
    return base.createConfigurationContext(config)
  }
}
