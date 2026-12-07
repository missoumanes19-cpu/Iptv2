package com.anes.tv.data

import com.anes.tv.R
import java.security.MessageDigest

fun sha1(s: String): String =
    MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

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
