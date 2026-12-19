package com.myremotecon.transport.webos

import android.content.Context
import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.protocol.webos.SsdpParser
import com.myremotecon.transport.MulticastLockHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

class WebOsDiscovery(context: Context) : DiscoveryService {
    override val mode: TransportMode = TransportMode.WEBOS
    private val multicast = MulticastLockHolder(context.applicationContext)

    override suspend fun discover(timeoutMs: Long): List<RemoteDevice> = withContext(Dispatchers.IO) {
        multicast.acquire()
        val found = linkedMapOf<String, RemoteDevice>()
        try {
            DatagramSocket(null).use { socket ->
                socket.reuseAddress = true
                socket.broadcast = true
                socket.soTimeout = 500
                socket.bind(InetSocketAddress(0))
                val payload = SsdpParser.searchRequest().toByteArray(Charsets.UTF_8)
                val targets = listOf(
                    InetAddress.getByName(SsdpParser.MULTICAST_HOST),
                    InetAddress.getByName("255.255.255.255"),
                )
                targets.forEach { address ->
                    socket.send(DatagramPacket(payload, payload.size, address, SsdpParser.MULTICAST_PORT))
                }
                val deadline = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val hit = SsdpParser.parse(raw)
                        if (!SsdpParser.isWebOs(hit, raw)) continue
                        val host = hit.host ?: packet.address.hostAddress ?: continue
                        val name = hit.location?.let { fetchFriendlyName(it) } ?: host
                        val device = RemoteDevice(
                            id = "WEBOS:$host",
                            name = name,
                            mode = TransportMode.WEBOS,
                            host = host,
                        )
                        found[device.id] = device
                    } catch (_: Exception) {
                        // Socket timeout keeps the loop alive until the deadline.
                    }
                }
            }
        } finally {
            multicast.release()
        }
        found.values.toList()
    }

    private fun fetchFriendlyName(location: String): String? {
        return try {
            val connection = URL(location).openConnection() as HttpURLConnection
            connection.connectTimeout = 800
            connection.readTimeout = 800
            connection.inputStream.bufferedReader().use { reader ->
                SsdpParser.friendlyNameFromDescription(reader.readText())
            }
        } catch (_: Exception) {
            null
        }
    }
}
