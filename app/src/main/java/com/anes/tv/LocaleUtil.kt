package com.anes.tv

import android.content.Context
import android.content.res.Configuration
import com.anes.tv.data.defaultLanguage
import java.util.Locale

/** Applies the language chosen in Settings (read straight from prefs: no applicationContext yet here). */
fun Context.withAppLocale(): Context {
    val tag = getSharedPreferences("anes_tv", Context.MODE_PRIVATE).getString("lang", null) ?: defaultLanguage()
    // Always Latin digits (0-9, French style), even when the Arabic language is selected.
    val locale = Locale.Builder().setLanguage(tag).setUnicodeLocaleKeyword("nu", "latn").build()
    Locale.setDefault(locale)
    val cfg = Configuration(resources.configuration)
    cfg.setLocale(locale)
    cfg.setLayoutDirection(locale)
    return createConfigurationContext(cfg)
}
