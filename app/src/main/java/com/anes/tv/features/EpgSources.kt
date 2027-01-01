package com.anes.tv.features

import android.content.Context
import java.io.File

class EpgSource(val id: String, val name: String, val url: String)

/** Built-in XMLTV guides: downloaded to the device, each one can be switched off or deleted. */
object EpgSources {
    val all = listOf(
        EpgSource("arabic", "الدليل العربي", "https://raw.githubusercontent.com/iimnm/arabic-epg/output/guide.xml.gz"),
        EpgSource("bein1", "beIN Sports", "https://epgshare01.online/epgshare01/epg_ripper_BEIN1.xml.gz"),
        EpgSource("ae1", "UAE / العربية", "https://epgshare01.online/epgshare01/epg_ripper_AE1.xml.gz"),
        EpgSource("aljazeera1", "الجزيرة", "https://epgshare01.online/epgshare01/epg_ripper_ALJAZEERA1.xml.gz"),
        EpgSource("fr1", "France", "https://epgshare01.online/epgshare01/epg_ripper_FR1.xml.gz"),
        EpgSource("uk1", "United Kingdom", "https://epgshare01.online/epgshare01/epg_ripper_UK1.xml.gz"),
        EpgSource("us2", "USA", "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz"),
        EpgSource("es1", "España", "https://epgshare01.online/epgshare01/epg_ripper_ES1.xml.gz"),
        EpgSource("de1", "Deutschland", "https://epgshare01.online/epgshare01/epg_ripper_DE1.xml.gz"),
        EpgSource("it1", "Italia", "https://epgshare01.online/epgshare01/epg_ripper_IT1.xml.gz"),
        EpgSource("tr1", "Türkiye", "https://epgshare01.online/epgshare01/epg_ripper_TR1.xml.gz"),
    )

    fun file(context: Context, id: String) = File(File(context.filesDir, "epg").apply { mkdirs() }, "$id.xml.gz")

    private fun prefs(context: Context) = context.getSharedPreferences("epg_sources", Context.MODE_PRIVATE)
    fun isEnabled(context: Context, id: String) = prefs(context).getBoolean(id, false)
    fun setEnabled(context: Context, id: String, on: Boolean) { prefs(context).edit().putBoolean(id, on).apply() }

    fun activeFiles(context: Context): List<File> =
        all.filter { isEnabled(context, it.id) }.map { file(context, it.id) }.filter { it.exists() }
}
