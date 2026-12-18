package com.anes.tv.data

import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Tiny gzip text cache with a TTL (6h by default), mirroring the Flutter app's Hive cache. */
class DiskCache(private val dir: File, private val ttlMs: Long = 6 * 3600_000L) {
    init { dir.mkdirs() }

    private fun file(key: String) = File(dir, sha1(key))

    fun get(key: String): String? {
        val f = file(key)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > ttlMs) return null
        return try {
            GZIPInputStream(f.inputStream().buffered()).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        }
    }

    /** The last saved copy even when it is older than the TTL: used when the server cannot be reached. */
    fun getStale(key: String): String? {
        val f = file(key)
        if (!f.exists()) return null
        return try {
            GZIPInputStream(f.inputStream().buffered()).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        }
    }

    fun put(key: String, text: String) {
        try {
            GZIPOutputStream(file(key).outputStream().buffered()).bufferedWriter().use { it.write(text) }
        } catch (_: Exception) {
        }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }
}
