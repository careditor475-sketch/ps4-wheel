package com.ps4wheel.app.net

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class FoundConsole(val address: String, val name: String, val standby: Boolean)

/** Finds PS4 consoles with the same UDP broadcast that Remote Play uses. */
object Discovery {
    private const val PS4_PORT = 987
    private val LOCAL_PORTS = 9303..9319
    private const val REQUEST = "SRCH * HTTP/1.1\ndevice-discovery-protocol-version:00020020\n"

    /** Blocks for about two seconds. Call from a background thread. */
    fun search(timeoutMs: Int = 2000): List<FoundConsole> {
        val found = LinkedHashMap<String, FoundConsole>()
        openSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = 250
            val request = REQUEST.toByteArray() + 0.toByte()
            for (target in broadcastAddresses()) {
                try {
                    socket.send(DatagramPacket(request, request.size, target, PS4_PORT))
                } catch (e: IOException) {
                    // an interface without a route; try the others
                }
            }
            val buffer = ByteArray(2048)
            val end = System.nanoTime() + timeoutMs * 1_000_000L
            while (System.nanoTime() < end) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                val address = packet.address.hostAddress ?: continue
                parse(address, String(packet.data, 0, packet.length))?.let { found[address] = it }
            }
        }
        return found.values.toList()
    }

    fun parse(address: String, response: String): FoundConsole? {
        val lines = response.trimEnd('\u0000').split('\n').map { it.trim() }
        val status = lines.firstOrNull()?.split(' ') ?: return null
        if (status.size < 2 || !status[0].startsWith("HTTP/")) return null
        val headers = lines.drop(1).mapNotNull {
            val colon = it.indexOf(':')
            if (colon < 0) null else it.substring(0, colon).lowercase() to it.substring(colon + 1).trim()
        }.toMap()
        if (headers["host-type"]?.equals("PS4", ignoreCase = true) != true) return null
        return FoundConsole(address, headers["host-name"] ?: "PS4", status[1] == "620")
    }

    private fun openSocket(): DatagramSocket {
        for (port in LOCAL_PORTS) {
            try {
                return DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
            } catch (e: IOException) {
                // port busy, try the next
            }
        }
        return DatagramSocket()
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val addresses = mutableListOf(InetAddress.getByName("255.255.255.255"))
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .forEach { nif -> nif.interfaceAddresses.mapNotNullTo(addresses) { it.broadcast } }
        return addresses.distinct()
    }
}
