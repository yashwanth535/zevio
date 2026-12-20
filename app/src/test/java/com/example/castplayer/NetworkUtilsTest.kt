package com.example.castplayer

import com.example.castplayer.util.NetworkUtils
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkUtilsTest {

    @Test
    fun isPrivateIpv4_identifiesLanSubnets() {
        assertTrue(NetworkUtils.isPrivateIpv4("192.168.1.42"))
        assertTrue(NetworkUtils.isPrivateIpv4("10.0.0.5"))
        assertTrue(NetworkUtils.isPrivateIpv4("172.16.4.1"))
        assertTrue(NetworkUtils.isPrivateIpv4("172.31.255.2"))
        assertFalse(NetworkUtils.isPrivateIpv4("172.32.0.1"))
        assertFalse(NetworkUtils.isPrivateIpv4("8.8.8.8"))
    }

    @Test
    fun classifyInterface_prioritizesWifiAndHotspotOverVpnAndCellular() {
        val (_, wifiPrio) = NetworkUtils.classifyInterface("wlan0", "192.168.1.10")
        val (_, hotspotPrio) = NetworkUtils.classifyInterface("ap0", "192.168.43.1")
        val (_, vpnPrio) = NetworkUtils.classifyInterface("tun0", "10.8.0.2")
        val (_, cellPrio) = NetworkUtils.classifyInterface("rmnet_data0", "10.120.4.9")

        assertTrue(wifiPrio < hotspotPrio)
        assertTrue(hotspotPrio < vpnPrio)
        assertTrue(vpnPrio < cellPrio)
    }
}
