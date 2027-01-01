package com.anes.tv.features

import java.util.Locale

/** Links a playlist channel to a channel of an external guide. An unsure match gives null. */
object EpgMatcher {
    private val arabicPrefix = Regex("^\\s*(?:\\[(?:ar|arb)]|(?:ar|arb|arabic)\\s*[|:-])\\s*")
    private val countryPrefix = Regex("^\\s*[\\[(|]?\\s*(fr|uk|us|usa|de|es|it|tr|ae|sa|qa|eg|dz|ma)\\s*[\\])|:\\-]+\\s*", RegexOption.IGNORE_CASE)
    private val separators = Regex("[^\\p{L}\\p{N}+]+")
    private val boundary = Regex("(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})")
    private val quality = setOf("hd", "fhd", "uhd", "sd", "4k", "8k", "hevc", "h265", "1080p", "720p", "raw", "ultra", "tod", "backup")

    /** Quality tags are ignored; numbers, MAX, XTRA and language tags stay significant. */
    fun key(name: String): String = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(arabicPrefix, "")
        .split(separators).filter { it.isNotEmpty() && it !in quality }
        .flatMap { it.split(boundary) }
        .joinToString("") { if (it == "sport") "sports" else it }

    /** [guide] maps a guide channel id to its display names. */
    class Index(guide: Map<String, List<String>>) {
        private val ids = guide.keys.associateBy { it.lowercase(Locale.ROOT) }
        private val byName: Map<String, Set<String>> = guide.flatMap { (id, names) ->
            // "beINSports1.qa@SD" also names its channel.
            (names + id.substringBefore('@').substringBeforeLast('.')).map { key(it) to id }
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }

        private fun byKey(name: String): String? = key(name).takeIf { it.length >= 3 }
            ?.let { (byName[it] ?: byName[it + "tv"] ?: byName[it.removeSuffix("tv")])?.singleOrNull() }

        /** "FR: TF1" may only take a guide channel of that country ("TF1.fr"). */
        private fun byCountry(name: String): String? {
            val prefix = countryPrefix.find(name) ?: return null
            val code = prefix.groupValues[1].lowercase(Locale.ROOT).let { if (it == "usa") "us" else it }
            return byKey(name.substring(prefix.range.last + 1))
                ?.takeIf { it.substringBefore('@').substringAfterLast('.').equals(code, ignoreCase = true) }
        }

        fun match(channelName: String, tvgId: String?): String? =
            tvgId?.let { ids[it.lowercase(Locale.ROOT)] } ?: byKey(channelName) ?: byCountry(channelName)
    }
}
