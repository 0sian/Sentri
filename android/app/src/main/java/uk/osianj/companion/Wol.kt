package uk.osianj.companion

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Wake-on-LAN. The PC must have it enabled in its BIOS/UEFI and network driver. */
object Wol {
    /** "aa:bb:cc:dd:ee:ff" or "aa-bb-..." -> 6 bytes, or null if malformed. */
    fun parseMac(mac: String): ByteArray? {
        val parts = mac.trim().split(':', '-')
        if (parts.size != 6) return null
        return ByteArray(6) { i -> parts[i].toIntOrNull(16)?.takeIf { it in 0..255 }?.toByte() ?: return null }
    }

    /** 6 x 0xFF then the MAC repeated 16 times. */
    fun magicPacket(mac: ByteArray): ByteArray {
        require(mac.size == 6)
        val out = ByteArray(6 + 16 * 6) { 0xFF.toByte() }
        for (i in 0 until 16) System.arraycopy(mac, 0, out, 6 + i * 6, 6)
        return out
    }

    /** Port `daemon/tools/wol_relay.py` listens on unless told otherwise. */
    const val RELAY_PORT = 40009

    /** "host" or "host:port" -> host and port, or null if blank or malformed. */
    fun parseRelay(relay: String): Pair<String, Int>? {
        val parts = relay.trim().split(':')
        if (parts.size > 2 || parts[0].isBlank()) return null
        val port = if (parts.size == 1) RELAY_PORT else parts[1].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return parts[0] to port
    }

    /**
     * Blocking: call off the main thread. Sends to the LAN broadcast address on ports 9 and 7, and to the
     * relay if there is one. Broadcasts don't cross a VPN, so away from home only the relay can wake the PC.
     * True if anything was sent; UDP can't tell us whether it arrived.
     */
    fun send(mac: String, relay: String = ""): Boolean {
        val bytes = parseMac(mac) ?: return false
        val packet = magicPacket(bytes)
        val targets = listOf("255.255.255.255" to 9, "255.255.255.255" to 7) + listOfNotNull(parseRelay(relay))
        // each on its own: on mobile data the broadcast can fail, and the relay must still be tried
        return targets.map { (host, port) ->
            runCatching {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    s.send(DatagramPacket(packet, packet.size, InetAddress.getByName(host), port))
                }
            }.isSuccess
        }.any { it }
    }
}
