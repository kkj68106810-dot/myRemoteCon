package com.myremotecon.transport

import android.content.Context
import android.net.wifi.WifiManager
import com.myremotecon.protocol.WakeOnLan
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class MulticastLockHolder(context: Context) {
    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val lock = wifi.createMulticastLock("myremotecon-mdns").apply { setReferenceCounted(true) }

    fun acquire() {
        if (!lock.isHeld) lock.acquire()
    }

    fun release() {
        if (lock.isHeld) lock.release()
    }
}

object WakeOnLanSender {
    fun send(mac: String, host: String? = null) {
        val packet = WakeOnLan.magicPacket(mac)
        DatagramSocket().use { socket ->
            socket.broadcast = true
            val targets = mutableListOf(InetAddress.getByName("255.255.255.255"))
            if (!host.isNullOrBlank()) {
                runCatching { targets += InetAddress.getByName(host) }
            }
            targets.forEach { address ->
                socket.send(DatagramPacket(packet, packet.size, address, 9))
            }
        }
    }
}
