package com.myremotecon.session

import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.DeviceStore
import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.RemoteTransport
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionPersistenceTest {
    @Test
    fun backgroundDoesNotDisconnectHealthySession() = runTest {
        val env = environment()
        val device = RemoteDevice("ANDROID_TV:10.0.0.2", "침실 TV", TransportMode.ANDROID_TV, host = "10.0.0.2")
        env.controller.connect(device)
        advanceUntilIdle()
        env.controller.onAppBackground()
        advanceUntilIdle()
        assertEquals(ConnectionPhase.CONNECTED, env.controller.state.value.connection.phase)
        assertFalse(env.android.disconnected)
        assertEquals(1, env.android.connectCount)
        env.controller.close()
    }

    @Test
    fun foregroundKeepsHealthySessionWithoutReconnect() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("ANDROID_TV:1", "TV", TransportMode.ANDROID_TV, host = "1.1.1.1"))
        advanceUntilIdle()
        env.android.healthy = true
        env.controller.onAppForeground()
        advanceUntilIdle()
        assertEquals(1, env.android.connectCount)
        assertEquals(ConnectionPhase.CONNECTED, env.controller.state.value.connection.phase)
        env.controller.close()
    }

    @Test
    fun foregroundReconnectsWhenSocketDiedWhileAway() = runTest {
        val env = environment()
        val device = RemoteDevice("ANDROID_TV:1", "침실 TV", TransportMode.ANDROID_TV, host = "1.1.1.1")
        env.controller.connect(device)
        advanceUntilIdle()
        env.android.healthy = false
        env.controller.onAppBackground()
        env.controller.onAppForeground()
        advanceUntilIdle()
        assertEquals(2, env.android.connectCount)
        assertEquals(ConnectionPhase.CONNECTED, env.controller.state.value.connection.phase)
        assertEquals("침실 TV", env.controller.state.value.connection.device?.name)
        env.controller.close()
    }

    @Test
    fun explicitDisconnectStopsSession() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("ANDROID_TV:1", "TV", TransportMode.ANDROID_TV, host = "1.1.1.1"))
        advanceUntilIdle()
        env.controller.disconnect()
        advanceUntilIdle()
        assertTrue(env.android.disconnected)
        assertEquals(ConnectionPhase.IDLE, env.controller.state.value.connection.phase)
        env.controller.close()
    }

    private fun TestScope.environment(): Env {
        val store = PersistenceMemoryStore()
        val android = PersistenceFakeTransport(TransportMode.ANDROID_TV)
        val controller = RemoteSessionController(
            transports = mapOf(
                TransportMode.ANDROID_TV to android,
                TransportMode.WEBOS to PersistenceFakeTransport(TransportMode.WEBOS),
                TransportMode.BLUETOOTH to PersistenceFakeTransport(TransportMode.BLUETOOTH),
            ),
            discoveries = mapOf(
                TransportMode.ANDROID_TV to PersistenceFakeDiscovery(TransportMode.ANDROID_TV),
                TransportMode.WEBOS to PersistenceFakeDiscovery(TransportMode.WEBOS),
                TransportMode.BLUETOOTH to PersistenceFakeDiscovery(TransportMode.BLUETOOTH),
            ),
            store = store,
            scope = this,
        )
        return Env(controller, android)
    }

    private data class Env(
        val controller: RemoteSessionController,
        val android: PersistenceFakeTransport,
    )
}

private class PersistenceMemoryStore : DeviceStore {
    private val devices = mutableListOf<RemoteDevice>()
    private var mode = TransportMode.ANDROID_TV
    override fun recentDevices(): List<RemoteDevice> = devices.toList()
    override fun save(device: RemoteDevice) {
        devices.removeAll { it.id == device.id }
        devices.add(0, device)
    }
    override fun clientCertificateAlias(): String = "test"
    override fun lastMode(): TransportMode = mode
    override fun saveLastMode(mode: TransportMode) {
        this.mode = mode
    }
}

private class PersistenceFakeDiscovery(override val mode: TransportMode) : DiscoveryService {
    override suspend fun discover(timeoutMs: Long): List<RemoteDevice> = emptyList()
}

private class PersistenceFakeTransport(override val mode: TransportMode) : RemoteTransport {
    private val _snapshot = MutableStateFlow(ConnectionSnapshot(mode = mode))
    override val snapshot: StateFlow<ConnectionSnapshot> = _snapshot
    var disconnected = false
    var healthy = true
    var connectCount = 0
    private var current: RemoteDevice? = null

    override suspend fun connect(device: RemoteDevice) {
        connectCount++
        disconnected = false
        healthy = true
        current = device
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTED,
            mode = mode,
            device = device,
            message = "연결됨",
        )
    }

    override suspend fun disconnect() {
        disconnected = true
        healthy = false
        _snapshot.value = ConnectionSnapshot(mode = mode, message = "연결되지 않음")
    }

    override fun isHealthy(): Boolean = healthy && _snapshot.value.phase == ConnectionPhase.CONNECTED

    override suspend fun send(command: RemoteCommand) = Unit
    override suspend fun sendText(text: String) = Unit
    override suspend fun launchApp(app: TvAppShortcut) = Unit
    override suspend fun pointer(event: PointerEvent) = Unit
}
