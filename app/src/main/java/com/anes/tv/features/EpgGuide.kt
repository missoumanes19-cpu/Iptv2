package com.anes.tv.features

import com.anes.tv.data.EpgItem

/** The downloaded XMLTV guide of the active server, shared by the lists and both players. */
object EpgGuide {
    @Volatile private var profileKey = ""
    @Volatile private var byChannel: Map<String, List<EpgItem>> = emptyMap()

    fun set(key: String, guide: Map<String, List<EpgItem>>) {
        byChannel = guide
        profileKey = key
    }

    /** Current and coming programmes; empty when this server has no guide for the channel. */
    fun upcoming(key: String, channelId: String): List<EpgItem> {
        if (key != profileKey) return emptyList()
        val now = System.currentTimeMillis() / 1000
        return byChannel[channelId].orEmpty().filter { it.endSec > now }
    }
}
