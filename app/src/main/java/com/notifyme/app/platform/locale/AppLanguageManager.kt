package com.notifyme.app.platform.locale

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.notifyme.app.domain.model.AppLanguage

/**
 * Applies and reads the in-app language through AppCompat's per-app locale support.
 * AppCompat/the system persist the choice (see AppLocalesMetadataHolderService in the manifest),
 * so this is the single source of truth for language; it is not duplicated in DataStore.
 * Applying a language recreates the activity.
 */
class AppLanguageManager {

    fun current(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        return when (locales[0]?.language) {
            AppLanguage.AMHARIC.tag -> AppLanguage.AMHARIC
            AppLanguage.ENGLISH.tag -> AppLanguage.ENGLISH
            else -> AppLanguage.SYSTEM
        }
    }

    fun apply(language: AppLanguage) {
        val locales = if (language == AppLanguage.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
