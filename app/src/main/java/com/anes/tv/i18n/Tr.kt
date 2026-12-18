package com.anes.tv.i18n

import androidx.compose.ui.unit.LayoutDirection

/** Picks the text for the app language: "ar", "fr" or "en". Anything else falls back to Arabic. */
fun tr(lang: String, ar: String, fr: String, en: String): String = when (lang) {
    "fr" -> fr
    "en" -> en
    else -> ar
}

/** RTL for Arabic, LTR for French and English. */
fun layoutDirectionFor(lang: String): LayoutDirection =
    if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
