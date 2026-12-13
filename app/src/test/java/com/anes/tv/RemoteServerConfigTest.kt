package com.anes.tv

import com.anes.tv.data.ProfileType
import com.anes.tv.data.RemoteServerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RemoteServerConfigTest {
    @Test fun parsesXtreamAndM3uEntries() {
        val json = """{"status":"active","server_name":"Test","xtream_servers":[{"server_name":"A","host":"https://example.com","username":"u","password":"p"},{"server_name":"B","m3u_url":"https://example.com/list.m3u"}]}"""
        val parsed = RemoteServerConfig.parse(json, "test")
        assertEquals(2, parsed.profiles.size)
        assertEquals(ProfileType.XTREAM, parsed.profiles[0].type)
        assertEquals(ProfileType.M3U_URL, parsed.profiles[1].type)
    }

    @Test fun rejectsMaintenanceConfig() {
        assertThrows(IllegalStateException::class.java) {
            RemoteServerConfig.parse("""{"status":"active","maintenance":true,"xtream_servers":[]}""", "test")
        }
    }
}
