package com.anes.tv

import android.content.Context
import android.content.res.Configuration
import com.anes.tv.data.defaultLanguage
import java.util.Locale

/** Applies the language chosen in Settings (read straight from prefs: no applicationContext yet here). */
fun Context.withAppLocale(): Context {
    val tag = getSharedPreferences("anes_tv", Context.MODE_PRIVATE).getString("lang", null) ?: defaultLanguage()
    // Arabic text with 0-9 digits instead of the Arabic-Indic ones.
    val locale = if (tag == "ar") Locale.forLanguageTag("ar-DZ-u-nu-latn") else Locale(tag)
    Locale.setDefault(locale)
    val cfg = Configuration(resources.configuration)
    cfg.setLocale(locale)
    cfg.setLayoutDirection(locale)
    return createConfigurationContext(cfg)
}
