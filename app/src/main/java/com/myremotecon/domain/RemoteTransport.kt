package com.myremotecon.domain

import kotlinx.coroutines.flow.StateFlow

interface RemoteTransport {
    val mode: TransportMode
    val snapshot: StateFlow<ConnectionSnapshot>

    suspend fun connect(device: RemoteDevice)
    suspend fun disconnect()
    suspend fun send(command: RemoteCommand)
    suspend fun sendText(text: String)
    suspend fun launchApp(app: TvAppShortcut)
    suspend fun pointer(event: PointerEvent)
    suspend fun submitPairingCode(code: String) {}
    suspend fun wake(device: RemoteDevice) {}
    suspend fun listExternalInputs(): List<ExternalInput> = emptyList()
    suspend fun switchInput(inputId: String) {
        send(RemoteCommand.INPUT)
    }
    fun isHealthy(): Boolean = snapshot.value.phase == ConnectionPhase.CONNECTED
    fun close() {}
}

interface DeviceStore {
    fun recentDevices(): List<RemoteDevice>
    fun save(device: RemoteDevice)
    fun clientCertificateAlias(): String
    fun lastMode(): TransportMode
    fun saveLastMode(mode: TransportMode)
}

interface DiscoveryService {
    val mode: TransportMode
    suspend fun discover(timeoutMs: Long = 4_000): List<RemoteDevice>
}
