package com.anes.tv.data

object M3uParser {
    // key="value", key='value' or key=value (no spaces)
    private val attrRegex = Regex("([\\w-]+)=(?:\"([^\"]*)\"|'([^']*)'|([^\\s,\"']+))")
    private val vodExt = setOf("mkv", "mp4", "avi", "mov", "wmv", "flv", "m4v")

    /** The comma that starts the display name: the first one that is not inside double quotes. */
    private fun nameComma(line: String): Int {
        var quoted = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') quoted = !quoted
            else if (c == ',' && !quoted) return i
        }
        return -1
    }

    /** Movies and episodes (Xtream-style /movie/ and /series/ paths, or video files) versus live streams. */
    fun kindOf(url: String): Kind {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (path.contains("/movie/") || path.contains("/series/") || path.contains("/vod/")) return Kind.VOD
        val ext = path.substringAfterLast('/', "").substringAfterLast('.', "")
        return if (ext in vodExt) Kind.VOD else Kind.LIVE
    }

    fun parse(body: String): List<Channel> {
        val out = ArrayList<Channel>()
        var attrs: Map<String, String>? = null
        var name = ""
        var extGroup = ""
        for (raw in body.lineSequence()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val comma = nameComma(line)
                val head = if (comma >= 0) line.substring(0, comma) else line
                attrs = attrRegex.findAll(head).associate { m ->
                    val v = m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
                    m.groupValues[1].lowercase() to v
                }
                name = if (comma >= 0) line.substring(comma + 1).trim() else ""
            } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                extGroup = line.substringAfter(':').trim()
            } else if (line.isNotEmpty() && !line.startsWith("#") && attrs != null) {
                val a = attrs
                val tvgId = a["tvg-id"].orEmpty()
                out.add(
                    Channel(
                        id = tvgId.ifEmpty { line.hashCode().toString() },
                        name = a["tvg-name"].orEmpty().ifEmpty { name }.ifEmpty { line.substringAfterLast('/') },
                        group = a["group-title"].orEmpty().ifEmpty { extGroup }.ifEmpty { "Other" },
                        logo = a["tvg-logo"].orEmpty(),
                        url = line,
                        epgId = tvgId.ifEmpty { null },
                        kind = kindOf(line),
                    )
                )
                attrs = null
                extGroup = ""
            }
        }
        return out
    }
}
