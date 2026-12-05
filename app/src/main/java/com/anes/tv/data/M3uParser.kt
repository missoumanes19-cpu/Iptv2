package com.anes.tv.data

object M3uParser {
    private val attrRegex = Regex("([\\w-]+)=\"([^\"]*)\"")

    fun parse(body: String): List<Channel> {
        val out = ArrayList<Channel>()
        var attrs: Map<String, String>? = null
        var name = ""
        for (raw in body.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF")) {
                attrs = attrRegex.findAll(line).associate { it.groupValues[1] to it.groupValues[2] }
                name = if (line.contains(',')) line.substringAfterLast(',').trim() else ""
            } else if (line.isNotEmpty() && !line.startsWith("#") && attrs != null) {
                val a = attrs
                val tvgId = a["tvg-id"].orEmpty()
                out.add(
                    Channel(
                        id = tvgId.ifEmpty { line.hashCode().toString() },
                        name = a["tvg-name"].orEmpty().ifEmpty { name },
                        group = a["group-title"].orEmpty().ifEmpty { "Other" },
                        logo = a["tvg-logo"].orEmpty(),
                        url = line,
                        epgId = tvgId.ifEmpty { null },
                    )
                )
                attrs = null
            }
        }
        return out
    }
}
