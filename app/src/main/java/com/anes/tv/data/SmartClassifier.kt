package com.anes.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Offline keyword classifier. It reads only the text the playlist gives (name, group, tvg-id),
 * so it needs no API key and no network.
 */
object SmartClassifier {

    // Order matters: the first category with a matching keyword wins.
    // "Documentary" is checked before "News" so "Al Jazeera Documentary" stays a documentary.
    private val rawCategories: List<Pair<ChannelCategory, List<String>>> = listOf(
        ChannelCategory.QURAN to listOf(
            "quran", "قرآن", "islamic", "دين", "إسلام", "makkah", "madinah", "sunnah",
            "iqraa", "almajd", "alresalah", "tilawah", "الحرم"
        ),
        ChannelCategory.DOCUMENTARY to listOf(
            "doc", "documentary", "وثائقي", "nat geo", "national geographic", "discovery",
            "history", "arte", "rmc decouverte", "animal planet", "aljazeera documentary"
        ),
        ChannelCategory.KIDS to listOf(
            "kids", "cartoon", "أطفال", "كرتون", "spacetoon", "mbc3", "cn", "cartoon network",
            "disney", "nick", "nickelodeon", "gulli", "toyor", "majid", "boomerang", "anime"
        ),
        ChannelCategory.MUSIC to listOf(
            "music", "أغاني", "موسيقى", "mtv", "mazzika", "rotana music", "wanasah", "nrj",
            "trace", "vevo", "hits", "concert", "rai", "radio"
        ),
        ChannelCategory.NEWS to listOf(
            "news", "أخبار", "aljazeera", "الجزيرة", "alarabiya", "العربية", "sky news", "bbc",
            "cnn", "france 24", "euronews", "rt", "cnews", "bfm", "dw"
        ),
        ChannelCategory.SPORTS to listOf(
            "sport", "رياضة", "bein", "ssc", "alkass", "dazn", "espn", "eurosport", "canal+",
            "viaplay", "setanta", "arena", "f1", "nba", "nfl", "real madrid tv", "mutv",
            "al ahly tv", "el heddaf", "equidia"
        ),
        ChannelCategory.MOVIES to listOf(
            "movie", "film", "cinema", "أفلام", "سينما", "hbo", "mbc2", "mbc max", "rotana cinema",
            "osn", "fox movies", "netflix", "starz", "showtime", "action", "drama", "bollywood"
        ),
    )

    private val rawLanguages: List<Pair<ChannelLanguage, List<String>>> = listOf(
        ChannelLanguage.AR to listOf("ar", "arab", "arabic", "dz", "algeria", "eg", "ksa", "ma", "tn"),
        ChannelLanguage.FR to listOf(
            "fr", "france", "french", "fr:", "canal+", "bfm", "cnews", "rmc", "arte", "gulli", "tf1", "m6"
        ),
        ChannelLanguage.EN to listOf(
            "en", "uk", "us", "usa", "eng", "english", "bbc", "cnn", "sky", "espn", "hbo", "fox"
        ),
    )

    private val categories = rawCategories.map { (c, kws) -> c to kws.map(::norm) }
    private val languages = rawLanguages.map { (l, kws) -> l to kws.map(::norm) }
    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    /** Lower case, accents removed, and the common Arabic spelling variants unified. */
    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ى', 'ي').replace('ة', 'ه')

    /**
     * Short words (up to 3 letters, like "cn", "rt", "ar") must match a whole word, so "cnn" is not "cn".
     * Longer words and phrases ("sport", "canal+", "fr:") match as substrings.
     */
    private fun hit(hay: String, tokens: Set<String>, keyword: String): Boolean =
        if (keyword.length > 3 || keyword.any { !it.isLetterOrDigit() }) hay.contains(keyword)
        else keyword in tokens

    private fun tokenize(hay: String): Set<String> =
        hay.split(splitter).filter { it.isNotEmpty() }.toSet()

    private class DictEntry(val alias: String, val category: ChannelCategory, val language: ChannelLanguage)

    private var dictionary: List<DictEntry>? = null

    /**
     * Loads assets/channel_names.json once. A known name overrides the keyword rules
     * (longest alias first). Without this call the keyword rules alone are used.
     */
    @Synchronized
    fun loadDictionary(context: Context) {
        if (dictionary != null) return
        dictionary = try {
            val root = JSONObject(context.assets.open("channel_names.json").bufferedReader().use { it.readText() })
            val arr = root.optJSONArray("channels") ?: JSONArray()
            val out = ArrayList<DictEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cat = runCatching { ChannelCategory.valueOf(o.optString("category")) }
                    .getOrDefault(ChannelCategory.OTHER)
                val lang = runCatching { ChannelLanguage.valueOf(o.optString("language")) }
                    .getOrDefault(ChannelLanguage.OTHER)
                val aliases = o.optJSONArray("aliases") ?: continue
                for (j in 0 until aliases.length()) {
                    val alias = norm(aliases.optString(j))
                    if (alias.isNotEmpty()) out.add(DictEntry(alias, cat, lang))
                }
            }
            out.sortedByDescending { it.alias.length }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun classify(ch: Channel): Channel {
        val raw = "${ch.name} | ${ch.group} | ${ch.epgId.orEmpty()}"
        val hay = norm(raw)
        val tokens = tokenize(hay)

        val known = dictionary?.firstOrNull { hit(hay, tokens, it.alias) }
        val keywordCategory = categories
            .firstOrNull { (_, kws) -> kws.any { hit(hay, tokens, it) } }
            ?.first ?: ChannelCategory.OTHER

        val category = known?.category?.takeIf { it != ChannelCategory.OTHER } ?: keywordCategory
        val language = known?.language?.takeIf { it != ChannelLanguage.OTHER } ?: languageOf(raw, hay, tokens)
        return ch.copy(category = category, language = language)
    }

    private val algeriaKeywords = listOf(
        "algeria", "algerie", "dz", "الجزائر", "ennahar", "echorouk", "canal algerie", "tv algerie"
    ).map(::norm)

    /** Algerian channel: a keyword from the Algeria list appears in name, group or tvg-id. */
    fun isAlgerian(ch: Channel): Boolean {
        val hay = norm("${ch.name} | ${ch.group} | ${ch.epgId.orEmpty()}")
        val tokens = tokenize(hay)
        return algeriaKeywords.any { hit(hay, tokens, it) }
    }

    /** Arabic script wins first, then the French keywords, then the English ones. */
    fun languageOf(raw: String, hay: String, tokens: Set<String>): ChannelLanguage {
        if (raw.any { it in '\u0600'..'\u06FF' }) return ChannelLanguage.AR
        for ((lang, kws) in languages) {
            if (kws.any { hit(hay, tokens, it) }) return lang
        }
        return ChannelLanguage.OTHER
    }
}

/** Orders channels by the app language. Inside one language, the playlist order is kept (stable sort). */
object LanguageSorter {
    fun order(appLang: String): List<ChannelLanguage> = when (appLang) {
        "fr" -> listOf(ChannelLanguage.FR, ChannelLanguage.AR, ChannelLanguage.EN, ChannelLanguage.OTHER)
        "en" -> listOf(ChannelLanguage.EN, ChannelLanguage.AR, ChannelLanguage.FR, ChannelLanguage.OTHER)
        else -> listOf(ChannelLanguage.AR, ChannelLanguage.FR, ChannelLanguage.EN, ChannelLanguage.OTHER)
    }

    fun sort(list: List<Channel>, appLang: String): List<Channel> {
        if (appLang == "ar") return list.sortedBy { arabicRank(it) }
        val rank = order(appLang).withIndex().associate { (i, lang) -> lang to i }
        return list.sortedBy { rank[it.language] ?: Int.MAX_VALUE }
    }

    /** Arabic app: Algeria, then Arabic sports, then other Arabic, then French, then the rest. */
    private fun arabicRank(c: Channel): Int = when {
        SmartClassifier.isAlgerian(c) -> 0
        c.language == ChannelLanguage.AR && c.category == ChannelCategory.SPORTS -> 1
        c.language == ChannelLanguage.AR -> 2
        c.language == ChannelLanguage.FR -> 3
        else -> 4
    }
}
