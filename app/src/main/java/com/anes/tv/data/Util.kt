package com.anes.tv.data

import com.anes.tv.R
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

fun sha1(s: String): String =
    MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(java.util.Locale.US, it) }

/** "arox.tv:80/" -> "http://arox.tv:80" */
fun normalizeHost(value: String): String {
    var v = value.trim()
    if (v.isEmpty()) throw UserError(R.string.err_host_empty)
    if (!v.startsWith("http://") && !v.startsWith("https://")) v = "http://$v"
    return v.trimEnd('/')
}

private val githubBlob = Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$")

/** Converts a github.com "blob" page link into its raw.githubusercontent.com equivalent. */
fun normalizeM3uUrl(input: String): String {
    val v = input.trim()
    val m = githubBlob.matchEntire(v) ?: return v
    val (user, repo, branch, path) = m.destructured
    return "https://raw.githubusercontent.com/$user/$repo/$branch/$path"
}

/**
 * Accepts whatever people paste into the Xtream "server" field: `host:port`, `http://host/c/`,
 * `http://host/player_api.php?username=u&password=p` or a full `get.php?...` playlist link.
 */
object XtreamLink {
    data class Parsed(val host: String, val user: String?, val pass: String?, val schemeGiven: Boolean)

    private val tail = setOf("player_api.php", "get.php", "c", "panel_api.php", "xmltv.php", "portal.php", "index.php", "index.html")

    fun parse(input: String): Parsed {
        val given = input.trim().startsWith("http://", true) || input.trim().startsWith("https://", true)
        val v = normalizeHost(input)
        val url = v.toHttpUrlOrNull() ?: return Parsed(v, null, null, given)
        val segments = url.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        while (segments.isNotEmpty() && segments.last().lowercase() in tail) segments.removeAt(segments.lastIndex)
        val b = HttpUrl.Builder().scheme(url.scheme).host(url.host)
        if (url.port != HttpUrl.defaultPort(url.scheme)) b.port(url.port)
        segments.forEach { b.addPathSegment(it) }
        return Parsed(
            host = b.build().toString().trimEnd('/'),
            user = url.queryParameter("username")?.takeIf { it.isNotBlank() },
            pass = url.queryParameter("password")?.takeIf { it.isNotBlank() },
            schemeGiven = given,
        )
    }

    /** Addresses to try in order: when no scheme was typed, plain http first and then https. */
    fun candidates(parsed: Parsed): List<String> {
        if (parsed.schemeGiven || !parsed.host.startsWith("http://")) return listOf(parsed.host)
        return listOf(parsed.host, "https://" + parsed.host.removePrefix("http://"))
    }
}
