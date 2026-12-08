package ru.qbernet.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.vpn.PingUtil
import ru.qbernet.mobile.vpn.SplitTunnel

class SplitTunnelTest {

    private val self = "ru.qbernet.mobile"

    @Test
    fun offRoutesEverythingExceptSelf() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Off,
            selected = setOf("com.android.chrome"),
            selfPackage = self,
        )
        assertTrue(result.allowed.isEmpty())
        assertEquals(listOf(self), result.disallowed)
    }

    @Test
    fun excludeKeepsSelectedAppsOutsideTunnel() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Exclude,
            selected = setOf("com.android.chrome", "org.telegram.messenger"),
            selfPackage = self,
        )
        assertTrue(result.allowed.isEmpty())
        assertEquals(
            setOf("com.android.chrome", "org.telegram.messenger", self),
            result.disallowed.toSet(),
        )
    }

    @Test
    fun includeAllowsOnlySelectedApps() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Include,
            selected = setOf("com.android.chrome"),
            selfPackage = self,
        )
        assertEquals(listOf("com.android.chrome"), result.allowed)
        assertTrue(result.disallowed.isEmpty())
    }

    @Test
    fun includeNeverMixesAllowedAndDisallowedLists() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Include,
            selected = setOf("com.android.chrome"),
            selfPackage = self,
            includeExtra = listOf("com.android.chrome"),
            excludeExtra = listOf("org.telegram.messenger"),
        )
        assertTrue(result.allowed.isNotEmpty())
        assertTrue(
            "Android rejects a VPN that mixes allowed and disallowed apps",
            result.disallowed.isEmpty(),
        )
        assertEquals(listOf("com.android.chrome"), result.allowed)
    }

    @Test
    fun includeWithEmptySelectionOnlyCoversSelf() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Include,
            selected = emptySet(),
            selfPackage = self,
        )
        assertEquals(listOf(self), result.allowed)
        assertTrue(result.disallowed.isEmpty())
    }

    @Test
    fun includeFiltersSelfOutOfSelection() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Include,
            selected = setOf(self, "com.android.chrome"),
            selfPackage = self,
        )
        assertEquals(listOf("com.android.chrome"), result.allowed)
    }

    @Test
    fun trimsAndDeduplicatesPackages() {
        val result = SplitTunnel.resolve(
            mode = SplitMode.Exclude,
            selected = setOf(" com.android.chrome ", "com.android.chrome", ""),
            selfPackage = self,
            excludeExtra = listOf(" com.android.chrome "),
        )
        assertEquals(
            setOf("com.android.chrome", self),
            result.disallowed.toSet(),
        )
        assertEquals(2, result.disallowed.size)
    }

    @Test
    fun parsesIcmpPingTime() {
        val output = "64 bytes from 89.208.96.167: icmp_seq=1 ttl=255 time=42.7 ms\n" +
            "\n--- de.example ping statistics ---\n" +
            "1 packets transmitted, 1 received, 0% packet loss"
        assertEquals(43, PingUtil.parseTime(output))
    }

    @Test
    fun parsesSubMillisecondPingTime() {
        assertEquals(1, PingUtil.parseTime("64 bytes from 1.1.1.1: time<1 ms"))
    }

    @Test
    fun ignoresPingOutputWithoutTime() {
        assertNull(PingUtil.parseTime("ping: unknown host example.invalid"))
        assertNull(PingUtil.parseTime(null))
    }
}
