/*
 * Ultra Game Mode+ Ultimate — Live Per-App Locale Controller
 * Author: Rakibul Islam Rifat / Black Rose
 * Copyright (c) 2026 Rakibul Islam Rifat (Black Rose). All rights reserved.
 */
package com.ultragamemode.plus.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Per-App Language Switcher using Android 13–17 (OriginOS 7) native [LocaleManager],
 * with seamless [Configuration] + [Activity.recreate] fallback for Android 12/12L (API 31–32).
 */
object LocaleHelper {
    private const val PREF_NAME = "ugm_locale_prefs"
    private const val KEY_LANG_TAG = "app_lang_tag"

    const val TAG_SYSTEM = "system"
    const val TAG_EN = "en"
    const val TAG_ZH_CN = "zh-CN"
    const val TAG_VI = "vi"
    const val TAG_RU = "ru"

    val SUPPORTED_TAGS: List<String> = listOf(TAG_SYSTEM, TAG_EN, TAG_ZH_CN, TAG_VI, TAG_RU)

    fun getSelectedTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val locales = lm?.applicationLocales
            if (locales != null) {
                if (locales.isEmpty) return TAG_SYSTEM
                return normalizeTag(locales[0]?.toLanguageTag().orEmpty())
            }
        }
        val saved = context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG_TAG, TAG_SYSTEM)
            .orEmpty()
        return normalizeTag(saved)
    }

    fun applyLanguage(context: Context, rawTag: String) {
        val normalized = normalizeTag(rawTag)
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG_TAG, normalized)
            .apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            if (lm != null) {
                lm.applicationLocales = if (normalized == TAG_SYSTEM) {
                    LocaleList.getEmptyLocaleList()
                } else {
                    LocaleList.forLanguageTags(normalized)
                }
                return
            }
        }
        (context as? Activity)?.recreate()
    }

    /** Wraps Context for API 31–32 Activities and background ForegroundServices. */
    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val tag = base.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG_TAG, TAG_SYSTEM)
            .orEmpty()
        val normalized = normalizeTag(tag)
        if (normalized == TAG_SYSTEM) return base
        val locale = Locale.forLanguageTag(normalized)
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocales(LocaleList(locale))
        return base.createConfigurationContext(cfg)
    }

    private fun normalizeTag(tag: String): String {
        val low = tag.trim().lowercase(Locale.US)
        return when {
            low.isEmpty() || low == TAG_SYSTEM -> TAG_SYSTEM
            low.startsWith("zh") -> TAG_ZH_CN
            low.startsWith("vi") -> TAG_VI
            low.startsWith("ru") -> TAG_RU
            low.startsWith("en") -> TAG_EN
            else -> TAG_SYSTEM
        }
    }
}
