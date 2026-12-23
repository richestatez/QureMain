package com.amdroid.qure.firewall

/**
 * Minimal, bounds-checked IPv4 TCP/UDP classifier for packets read from Android TUN.
 * It classifies only; it does not implement TCP/UDP sessions or packet forwarding.
 */
data class PacketMetadata(val protocol: TransportProtocol, val destinationPort: Int?, val totalLength: Int)

object Ipv4PacketClassifier {
    fun classify(packet: ByteArray, length: Int = packet.size): PacketMetadata? {
        if (length < 20 || length > packet.size) return null
        val version = (packet[0].toInt() ushr 4) and 0x0f
        if (version != 4) return null
        val headerLength = (packet[0].toInt() and 0x0f) * 4
        if (headerLength < 20 || headerLength > length) return null
        val totalLength = u16(packet, 2)
        if (totalLength < headerLength || totalLength > length) return null
        val fragment = u16(packet, 6)
        // Non-initial fragments do not contain transport ports.
        if ((fragment and 0x1fff) != 0) return PacketMetadata(TransportProtocol.OTHER, null, totalLength)
        return when (packet[9].toInt() and 0xff) {
            6 -> if (totalLength >= headerLength + 20) PacketMetadata(TransportProtocol.TCP, u16(packet, headerLength + 2), totalLength) else null
            17 -> if (totalLength >= headerLength + 8) PacketMetadata(TransportProtocol.UDP, u16(packet, headerLength + 2), totalLength) else null
            else -> PacketMetadata(TransportProtocol.OTHER, null, totalLength)
        }
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)
}
