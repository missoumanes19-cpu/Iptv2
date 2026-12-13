package com.anes.tv.features

/** Keeps links and login details out of messages the user can see (errors, logs, profile rows). */
object Privacy {
    /** Replaces every http(s) link inside a text with a hidden marker. */
    fun stripUrls(s: String): String = s.replace(Regex("https?://[^\\s,)\\]]+"), "•••")

    /** A link as it may be shown: stream paths and credentials are hidden. */
    fun maskUrl(url: String): String = url
        .replace(Regex("/(live|movie|series)/[^/]+/[^/]+/"), "/$1/•••/•••/")
        .replace(Regex("(username|password|token)=([^&]+)", RegexOption.IGNORE_CASE), "$1=•••")
        .replaceFirst(Regex("//[^/@]+@"), "//")
}
