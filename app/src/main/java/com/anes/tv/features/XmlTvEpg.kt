package com.anes.tv.features

import android.util.Xml
import com.anes.tv.data.EpgItem
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Streaming XMLTV parser; handles common YYYYMMDDhhmmss +/-HHMM timestamps. */
object XmlTvEpg {
    fun parse(input: InputStream, channelId: String? = null, fromSec: Long = 0, toSec: Long = Long.MAX_VALUE): List<EpgItem> {
        val parser = Xml.newPullParser().apply { setInput(input, null) // the file declares its own encoding }
        val out = mutableListOf<EpgItem>()
        var event = parser.eventType
        var start = 0L; var stop = 0L; var title = ""; var currentChannel = ""; var insideProgramme = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        insideProgramme = true
                        start = parseTime(parser.getAttributeValue(null, "start"))
                        stop = parseTime(parser.getAttributeValue(null, "stop"))
                        currentChannel = parser.getAttributeValue(null, "channel").orEmpty()
                        title = ""
                    }
                    "title" -> if (insideProgramme) title = parser.nextText().trim()
                }
                XmlPullParser.END_TAG -> if (parser.name == "programme" && insideProgramme) {
                    if ((channelId == null || channelId == currentChannel) && title.isNotBlank() && stop > start && stop > fromSec && start < toSec) {
                        out += EpgItem(title, start, stop, currentChannel)
                    }
                    insideProgramme = false
                }
            }
            event = parser.next()
        }
        return out.sortedBy { it.startSec }
    }

    private fun parseTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
        for (pattern in formats) try {
            val f = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false; timeZone = TimeZone.getTimeZone("UTC") }
            return f.parse(raw.trim())?.time?.div(1000L) ?: 0L
        } catch (_: Exception) { }
        return 0L
    }
}
