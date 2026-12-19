package com.myremotecon.transport.androidtv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.protocol.androidtv.HostSelector
import com.myremotecon.transport.MulticastLockHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.InetAddress
import kotlin.coroutines.resume

class AndroidTvDiscovery(context: Context) : DiscoveryService {
    override val mode: TransportMode = TransportMode.ANDROID_TV
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val multicast = MulticastLockHolder(appContext)

    override suspend fun discover(timeoutMs: Long): List<RemoteDevice> {
        multicast.acquire()
        val found = linkedMapOf<String, RemoteDevice>()
        try {
            suspendCancellableCoroutine { cont ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                    override fun onDiscoveryStarted(serviceType: String?) = Unit
                    override fun onDiscoveryStopped(serviceType: String?) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                val host = HostSelector.preferReachableHost(resolvedAddresses(resolved)) ?: return
                                val name = resolved.serviceName ?: host
                                val remotePort = resolved.port.takeIf { it > 0 } ?: AndroidTvTransport.REMOTE_PORT
                                val device = RemoteDevice(
                                    id = "ANDROID_TV:$host",
                                    name = name,
                                    mode = TransportMode.ANDROID_TV,
                                    host = host,
                                    port = remotePort,
                                )
                                synchronized(found) { found[device.id] = device }
                            }
                        })
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                }
                nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
                cont.invokeOnCancellation {
                    runCatching { nsd.stopServiceDiscovery(listener) }
                }
                if (cont.isActive) cont.resume(Unit)
                activeListener = listener
            }
            delay(timeoutMs)
            activeListener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
            activeListener = null
        } finally {
            multicast.release()
        }
        return found.values.toList()
    }

    @Volatile
    private var activeListener: NsdManager.DiscoveryListener? = null

    companion object {
        const val SERVICE_TYPE = "_androidtvremote2._tcp."

        fun resolvedAddresses(resolved: NsdServiceInfo): List<String?> {
            val addresses = mutableListOf<String?>()
            if (Build.VERSION.SDK_INT >= 34) {
                resolved.hostAddresses.forEach { address ->
                    addresses += address.hostAddress
                    addresses += ipv4Literal(address)
                }
            }
            @Suppress("DEPRECATION")
            val legacy = resolved.host
            addresses += legacy?.hostAddress
            addresses += ipv4Literal(legacy)
            return addresses
        }

        private fun ipv4Literal(address: InetAddress?): String? {
            val host = address?.hostAddress ?: return null
            return host.takeIf { HostSelector.isIpv4(HostSelector.normalize(it).orEmpty()) }
        }
    }
}
