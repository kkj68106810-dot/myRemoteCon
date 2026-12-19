package com.myremotecon.protocol.androidtv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostSelectorTest {
    @Test
    fun prefersIpv4OverIpv6AndStripsZoneId() {
        val chosen = HostSelector.preferReachableHost(
            listOf("fe80::1%wlan0", "192.168.43.20", "2001:db8::10"),
        )
        assertEquals("192.168.43.20", chosen)
    }

    @Test
    fun normalizesBracketedIpv6() {
        assertEquals("fe80::abcd", HostSelector.normalize("[fe80::abcd%wlan0]"))
    }

    @Test
    fun returnsNullWhenEmpty() {
        assertNull(HostSelector.preferReachableHost(listOf(null, "  ")))
    }
}
