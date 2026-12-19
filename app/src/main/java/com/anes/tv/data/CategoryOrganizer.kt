package com.anes.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Language families recognised from the name of a package (category). */
object CategoryLanguage {
    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ى', 'ي').replace('ة', 'ه')

    private val tokenSplit = Regex("[^\\p{L}\\p{N}]+")

    private val arabic = setOf(
        "ar", "arab", "arabe", "arabes", "arabic", "arabia", "عربي", "عربيه", "العربيه", "عرب", "العرب",
        "dz", "algeria", "algerie", "الجزائر", "جزائري", "جزائريه", "maroc", "morocco", "المغرب", "مغربي",
        "tunisie", "tunisia", "تونس", "تونسي", "egypt", "egypte", "مصر", "مصري", "saudi", "ksa", "السعوديه",
        "uae", "emirates", "الامارات", "gulf", "خليج", "الخليج", "iraq", "irak", "العراق", "lebanon", "liban", "لبنان",
        "syria", "syrie", "سوريا", "jordan", "jordanie", "الاردن", "libya", "libye", "ليبيا", "palestine", "فلسطين",
        "qatar", "قطر", "kuwait", "koweit", "الكويت", "oman", "yemen", "sudan", "mauritanie", "mauritania", "موريتانيا",
    ).map(::norm).toSet()

    private val french = setOf(
        "fr", "fra", "france", "french", "francais", "francaise", "فرنسي", "فرنسيه", "فرنسا", "الفرنسيه",
        "belgique", "belgium", "quebec", "romande",
    ).map(::norm).toSet()

    private val english = setOf(
        "en", "eng", "english", "anglais", "uk", "usa", "us", "american", "british", "انجليزي", "انكليزي",
        "انجليزيه", "الانجليزيه", "بريطانيا", "امريكا", "امريكي",
    ).map(::norm).toSet()

    /** @return "ar", "fr", "en" or null when the name does not say. The earliest matching word wins. */
    fun detect(name: String): String? {
        val tokens = norm(name).split(tokenSplit).filter { it.isNotEmpty() }
        for (t in tokens) {
            when (t) {
                in arabic -> return "ar"
                in french -> return "fr"
                in english -> return "en"
            }
        }
        // Names written in Arabic script without a known keyword are Arabic.
        return if (name.any { it in '\u0600'..'\u06FF' }) "ar" else null
    }
}

/** What the user chose for one list (one server + one section). */
data class CategoryPrefs(
    /** Packages pinned to the top, in the user's order. */
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val renamed: Map<String, String> = emptyMap(),
    /** Channels / movies / series removed from the list (by favKey). */
    val hiddenItems: Set<String> = emptySet(),
    /** favKey -> package the item was moved to (an existing package or a new one). */
    val movedItems: Map<String, String> = emptyMap(),
    /** When true, packages of the app language come first (after the pinned ones). */
    val languageFirst: Boolean = true,
) {
    val isDefault: Boolean
        get() = order.isEmpty() && hidden.isEmpty() && renamed.isEmpty() && hiddenItems.isEmpty() && movedItems.isEmpty()

    fun toJson(): String = JSONObject()
        .put("order", JSONArray(order))
        .put("hidden", JSONArray(hidden.toList()))
        .put("renamed", JSONObject(renamed as Map<*, *>))
        .put("hiddenItems", JSONArray(hiddenItems.toList()))
        .put("movedItems", JSONObject(movedItems as Map<*, *>))
        .put("languageFirst", languageFirst)
        .toString()

    companion object {
        private fun JSONArray?.strings(): List<String> =
            if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }

        private fun JSONObject?.strMap(): Map<String, String> {
            if (this == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            keys().forEach { k -> optString(k).takeIf { it.isNotEmpty() }?.let { out[k] = it } }
            return out
        }

        fun fromJson(text: String?): CategoryPrefs {
            if (text.isNullOrBlank()) return CategoryPrefs()
            return try {
                val o = JSONObject(text)
                CategoryPrefs(
                    order = o.optJSONArray("order").strings().distinct(),
                    hidden = o.optJSONArray("hidden").strings().toSet(),
                    renamed = o.optJSONObject("renamed").strMap(),
                    hiddenItems = o.optJSONArray("hiddenItems").strings().toSet(),
                    movedItems = o.optJSONObject("movedItems").strMap(),
                    languageFirst = o.optBoolean("languageFirst", true),
                )
            } catch (e: org.json.JSONException) {
                CategoryPrefs()
            }
        }
    }
}

/** Pure functions: apply the user's edits to a loaded list, and edit the prefs themselves. */
object CategoryOrganizer {

    /** Applies hidden items, moved items and hidden packages. Order of the remaining items is kept. */
    fun applyItemEdits(items: List<Channel>, prefs: CategoryPrefs): List<Channel> {
        if (prefs.isDefault) return items
        val out = ArrayList<Channel>(items.size)
        for (ch in items) {
            val key = ch.favKey
            if (key in prefs.hiddenItems) continue
            val moved = prefs.movedItems[key]
            val edited = if (moved != null && moved != ch.group) ch.copy(group = moved) else ch
            if (edited.group in prefs.hidden) continue
            out.add(edited)
        }
        return out
    }

    /** Package names in display order: pinned, then the app language's packages, then the rest. */
    fun orderedNames(serverOrder: List<String>, prefs: CategoryPrefs, language: String): List<String> {
        val visible = serverOrder.filter { it !in prefs.hidden }
        val present = visible.toHashSet()
        val pinned = prefs.order.filter { it in present }
        val pinnedSet = pinned.toHashSet()
        val rest = visible.filter { it !in pinnedSet }
        val sorted = if (prefs.languageFirst) {
            // sortedBy is stable: the server's own order is kept inside each part.
            rest.sortedBy { if (CategoryLanguage.detect(it) == language) 0 else 1 }
        } else rest
        return pinned + sorted
    }

    /** Names of all packages of [items] in the server's order, plus packages created by moves. */
    fun serverOrder(items: List<Channel>): List<String> {
        val seen = LinkedHashSet<String>()
        items.forEach { seen.add(it.group) }
        return seen.toList()
    }

    fun label(name: String, prefs: CategoryPrefs): String = prefs.renamed[name]?.takeIf { it.isNotBlank() } ?: name

    // ---- edits on prefs (each returns a new object) ----

    fun pinTop(p: CategoryPrefs, name: String) = p.copy(order = listOf(name) + p.order.filter { it != name })

    /** Moves [name] by [delta] places inside [visible] (the list the user currently sees) and freezes that order. */
    fun move(p: CategoryPrefs, visible: List<String>, name: String, delta: Int): CategoryPrefs {
        val list = visible.toMutableList()
        val i = list.indexOf(name)
        val j = i + delta
        if (i < 0 || j !in list.indices) return p
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        return p.copy(order = list)
    }

    /** Moves [name] to the 0-based position [target] inside [visible] and freezes that order. */
    fun moveTo(p: CategoryPrefs, visible: List<String>, name: String, target: Int): CategoryPrefs {
        val list = visible.toMutableList()
        val i = list.indexOf(name)
        if (i < 0) return p
        list.removeAt(i)
        list.add(target.coerceIn(0, list.size), name)
        return p.copy(order = list)
    }

    fun setHidden(p: CategoryPrefs, name: String, hide: Boolean) =
        p.copy(hidden = if (hide) p.hidden + name else p.hidden - name)

    fun rename(p: CategoryPrefs, name: String, newLabel: String): CategoryPrefs {
        val t = newLabel.trim()
        return p.copy(renamed = if (t.isEmpty() || t == name) p.renamed - name else p.renamed + (name to t))
    }

    fun hideItem(p: CategoryPrefs, favKey: String, hide: Boolean) =
        p.copy(hiddenItems = if (hide) p.hiddenItems + favKey else p.hiddenItems - favKey)

    /** [original] is the item's package as the server sent it: moving it back clears the move. */
    fun moveItem(p: CategoryPrefs, favKey: String, original: String, target: String): CategoryPrefs {
        val t = target.trim()
        return p.copy(movedItems = if (t.isEmpty() || t == original) p.movedItems - favKey else p.movedItems + (favKey to t))
    }

    fun resetOrder(p: CategoryPrefs) = p.copy(order = emptyList())
}

/** Saves [CategoryPrefs] per server and section inside the normal app preferences (so backups include them). */
class CategoryPrefsStore(private val store: Store) {
    private fun key(profileKey: String, kind: Kind) = "catprefs_${sha1(profileKey).take(12)}_${kind.name}"

    fun load(profileKey: String, kind: Kind): CategoryPrefs = CategoryPrefs.fromJson(store.getJson(key(profileKey, kind)))

    fun save(profileKey: String, kind: Kind, prefs: CategoryPrefs) {
        store.putJson(key(profileKey, kind), if (prefs.isDefault && prefs.languageFirst) null else prefs.toJson())
    }
}
