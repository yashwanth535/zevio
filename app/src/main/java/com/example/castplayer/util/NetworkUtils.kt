package com.example.castplayer.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface

data class NetworkEndpoint(
    val interfaceName: String,
    val ipAddress: String,
    val label: String,
    val priority: Int
)

object NetworkUtils {

    fun getLocalNetworkEndpoints(): List<NetworkEndpoint> {
        val interfaces = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val endpoints = mutableListOf<NetworkEndpoint>()
        for (iface in interfaces) {
            val isUp = try {
                iface.isUp && !iface.isLoopback && !iface.isVirtual
            } catch (_: Exception) {
                false
            }
            if (!isUp) continue

            val name = iface.name.orEmpty().lowercase()
            for (addr in iface.inetAddresses.toList()) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress ?: continue
                    val (label, priority) = classifyInterface(name, ip)
                    endpoints.add(
                        NetworkEndpoint(
                            interfaceName = iface.name.orEmpty(),
                            ipAddress = ip,
                            label = label,
                            priority = priority
                        )
                    )
                }
            }
        }

        return endpoints.sortedBy { it.priority }
    }

    fun getPreferredLocalIp(): String {
        return getLocalNetworkEndpoints().firstOrNull()?.ipAddress ?: "127.0.0.1"
    }

    internal fun classifyInterface(ifaceName: String, ip: String): Pair<String, Int> {
        val lower = ifaceName.lowercase()
        val isPrivateLan = isPrivateIpv4(ip)

        return when {
            lower.startsWith("wlan") || lower.startsWith("wifi") ->
                "Wi-Fi" to if (isPrivateLan) 1 else 5
            lower.startsWith("ap") || lower.startsWith("swlan") || lower.startsWith("softap") ->
                "Hotspot" to if (isPrivateLan) 2 else 6
            lower.startsWith("eth") || lower.startsWith("en") ->
                "Ethernet" to if (isPrivateLan) 3 else 7
            lower.startsWith("rndis") || lower.startsWith("usb") ->
                "USB Tethering" to if (isPrivateLan) 4 else 8
            lower.startsWith("tun") || lower.startsWith("tap") || lower.startsWith("ppp") ->
                "VPN" to 50
            lower.startsWith("rmnet") || lower.startsWith("ccmni") || lower.startsWith("pdp") ->
                "Mobile Data" to 90
            isPrivateLan ->
                "Local Network ($ifaceName)" to 10
            else ->
                ifaceName.ifBlank { "Network" } to 80
        }
    }

    internal fun isPrivateIpv4(ip: String): Boolean {
        val parts = ip.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        val a = parts[0]
        val b = parts[1]
        return a == 10 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    pixels[rowOffset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }
}
