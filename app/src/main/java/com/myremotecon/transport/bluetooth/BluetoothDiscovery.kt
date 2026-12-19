package com.myremotecon.transport.bluetooth

import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode

class BluetoothDiscovery(
    private val transport: BluetoothHidTransport,
) : DiscoveryService {
    override val mode: TransportMode = TransportMode.BLUETOOTH

    override suspend fun discover(timeoutMs: Long): List<RemoteDevice> {
        transport.availabilityMessage()?.let { throw IllegalStateException(it) }
        transport.ensureProfile()
        return transport.bondedDevices()
    }
}
