package com.thelukez.unsalted.ui.settings

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import com.thelukez.unsalted.domain.model.AppLanguage

/** Reads and sets the per-app language through the system. The system stores the choice and recreates the activity. */
object AppLocaleController {
    fun current(context: Context): AppLanguage {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) AppLanguage.System else AppLanguage.fromTag(locales[0].toLanguageTag())
    }

    fun set(context: Context, language: AppLanguage) {
        val locales = language.tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
        context.getSystemService(LocaleManager::class.java).applicationLocales = locales
    }
}
