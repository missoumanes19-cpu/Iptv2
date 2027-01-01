package com.anes.tv.features

import android.util.Xml
import com.anes.tv.data.EpgItem
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Streaming XMLTV parser; handles YYYYMMDDhhmmss timestamps with an optional +/-HHMM offset. */
object XmlTvEpg {

    fun parse(
        input: InputStream,
        channelId: String? = null,
        fromSec: Long = 0,
        toSec: Long = Long.MAX_VALUE,
        /** Filled with the guide's channel ids and display names. */
        names: MutableMap<String, MutableList<String>>? = null,
        /** Programmes of other channels are dropped while reading, to save memory. */
        keep: ((String) -> Boolean)? = null,
    ): List<EpgItem> {
        val parser = Xml.newPullParser().apply {
            // Let the XML document declare its own encoding.
            setInput(input, null)
        }

        val out = mutableListOf<EpgItem>()
        var event = parser.eventType
        var start = 0L
        var stop = 0L
        var title = ""
        var currentChannel = ""
        var insideProgramme = false
        var detail = ""
        var guideId = ""

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        insideProgramme = true
                        start = parseTime(parser.getAttributeValue(null, "start"))
                        stop = parseTime(parser.getAttributeValue(null, "stop"))
                        currentChannel = parser.getAttributeValue(null, "channel").orEmpty()
                        title = ""
                        detail = ""
                    }

                    // Many guides name the two teams only here.
                    "sub-title", "desc" -> if (insideProgramme) detail = "$detail ${parser.nextText().trim()}".trim().take(220)

                    "channel" -> {
                        guideId = parser.getAttributeValue(null, "id").orEmpty()
                        if (guideId.isNotBlank()) names?.getOrPut(guideId) { mutableListOf() }
                    }

                    "display-name" -> names?.get(guideId)?.add(parser.nextText().trim())

                    "title" -> {
                        if (insideProgramme) {
                            title = parser.nextText().trim()
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (parser.name == "programme" && insideProgramme) {
                        val channelMatches = (channelId == null || channelId == currentChannel) && keep?.invoke(currentChannel) != false
                        val overlapsRequestedRange = stop > fromSec && start < toSec
                        if (channelMatches && title.isNotBlank() && stop > start && overlapsRequestedRange) {
                            out += EpgItem(title, start, stop, currentChannel, detail)
                        }
                        insideProgramme = false
                    }
                }
            }
            event = parser.next()
        }

        return out.sortedBy { it.startSec }
    }

    private fun parseTime(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0L

        val hasOffset = Regex("""[+-][0-9]{4}$""").containsMatchIn(value)
        val pattern = if (hasOffset) "yyyyMMddHHmmss Z" else "yyyyMMddHHmmss"

        return try {
            SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(value)?.time?.div(1000L) ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}
