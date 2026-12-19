package com.myremotecon.session

import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.DeviceStore
import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.PairingKind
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
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteSessionControllerTest {
    @Test
    fun connectMovesToConnectedAndPersistsDevice() = runTest {
        val env = environment()
        val device = RemoteDevice("ANDROID_TV:10.0.0.2", "거실 TV", TransportMode.ANDROID_TV, host = "10.0.0.2")
        env.controller.connect(device)
        advanceUntilIdle()
        assertEquals(ConnectionPhase.CONNECTED, env.controller.state.value.connection.phase)
        assertEquals("거실 TV", env.controller.state.value.connection.device?.name)
        assertTrue(env.store.recentDevices().any { it.id == device.id })
        env.controller.close()
    }

    @Test
    fun pairingRequiredThenCodeCompletesConnection() = runTest {
        val env = environment()
        env.android.pairOnConnect = true
        val device = RemoteDevice("ANDROID_TV:10.0.0.8", "침실 TV", TransportMode.ANDROID_TV, host = "10.0.0.8")
        env.controller.connect(device)
        advanceUntilIdle()
        assertEquals(ConnectionPhase.AWAITING_PAIRING, env.controller.state.value.connection.phase)
        assertEquals(PairingKind.ANDROID_TV_CODE, env.controller.state.value.connection.pairingKind)
        env.controller.setPairingCode("a1b2c3")
        env.controller.submitPairingCode()
        advanceUntilIdle()
        assertEquals(ConnectionPhase.CONNECTED, env.controller.state.value.connection.phase)
        assertEquals("A1B2C3", env.android.lastPairingCode)
        env.controller.close()
    }

    @Test
    fun modeSwitchDisconnectsPreviousTransport() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("ANDROID_TV:1", "TV", TransportMode.ANDROID_TV, host = "1.1.1.1"))
        advanceUntilIdle()
        env.controller.selectMode(TransportMode.WEBOS)
        advanceUntilIdle()
        assertEquals(TransportMode.WEBOS, env.controller.state.value.connection.mode)
        assertEquals(ConnectionPhase.IDLE, env.controller.state.value.connection.phase)
        assertTrue(env.android.disconnected)
        assertTrue(env.controller.state.value.pickerOpen)
        env.controller.close()
    }

    @Test
    fun commandIsForwardedOnlyAfterConnect() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("WEBOS:9", "LG", TransportMode.WEBOS, host = "9.9.9.9"))
        advanceUntilIdle()
        env.controller.send(RemoteCommand.HOME)
        advanceUntilIdle()
        assertEquals(listOf(RemoteCommand.HOME), env.webos.commands)
        env.controller.close()
    }

    @Test
    fun inputPickerOpensAndForwardsHdmiCommand() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("ANDROID_TV:1", "TV", TransportMode.ANDROID_TV, host = "1.1.1.1"))
        advanceUntilIdle()
        env.controller.openInputPicker(true)
        advanceUntilIdle()
        assertTrue(env.controller.state.value.inputPickerOpen)
        env.controller.send(RemoteCommand.HDMI_1)
        advanceUntilIdle()
        assertEquals(listOf(RemoteCommand.HDMI_1), env.android.commands)
        env.controller.openInputPicker(false)
        assertEquals(false, env.controller.state.value.inputPickerOpen)
        env.controller.close()
    }

    @Test
    fun disconnectReturnsToIdle() = runTest {
        val env = environment()
        env.controller.connect(RemoteDevice("ANDROID_TV:1", "TV", TransportMode.ANDROID_TV, host = "1.1.1.1"))
        advanceUntilIdle()
        env.controller.disconnect()
        advanceUntilIdle()
        assertEquals(ConnectionPhase.IDLE, env.controller.state.value.connection.phase)
        assertTrue(env.android.disconnected)
        env.controller.close()
    }

    private fun TestScope.environment(): Env {
        val store = MemoryStore()
        val android = FakeTransport(TransportMode.ANDROID_TV)
        val webos = FakeTransport(TransportMode.WEBOS)
        val bluetooth = FakeTransport(TransportMode.BLUETOOTH)
        val controller = RemoteSessionController(
            transports = mapOf(
                TransportMode.ANDROID_TV to android,
                TransportMode.WEBOS to webos,
                TransportMode.BLUETOOTH to bluetooth,
            ),
            discoveries = mapOf(
                TransportMode.ANDROID_TV to FakeDiscovery(TransportMode.ANDROID_TV),
                TransportMode.WEBOS to FakeDiscovery(TransportMode.WEBOS),
                TransportMode.BLUETOOTH to FakeDiscovery(TransportMode.BLUETOOTH),
            ),
            store = store,
            scope = this,
        )
        return Env(controller, store, android, webos)
    }

    private data class Env(
        val controller: RemoteSessionController,
        val store: MemoryStore,
        val android: FakeTransport,
        val webos: FakeTransport,
    )
}

private class MemoryStore : DeviceStore {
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

private class FakeDiscovery(override val mode: TransportMode) : DiscoveryService {
    override suspend fun discover(timeoutMs: Long): List<RemoteDevice> = emptyList()
}

private class FakeTransport(override val mode: TransportMode) : RemoteTransport {
    private val _snapshot = MutableStateFlow(ConnectionSnapshot(mode = mode))
    override val snapshot: StateFlow<ConnectionSnapshot> = _snapshot
    var pairOnConnect = false
    var disconnected = false
    var lastPairingCode: String? = null
    val commands = mutableListOf<RemoteCommand>()
    private var current: RemoteDevice? = null

    override suspend fun connect(device: RemoteDevice) {
        disconnected = false
        current = device
        if (pairOnConnect) {
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.AWAITING_PAIRING,
                mode = mode,
                device = device,
                pairingKind = PairingKind.ANDROID_TV_CODE,
                message = "코드 입력",
            )
        } else {
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.CONNECTED,
                mode = mode,
                device = device,
                message = "연결됨",
            )
        }
    }

    override suspend fun submitPairingCode(code: String) {
        lastPairingCode = code
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTED,
            mode = mode,
            device = current,
            message = "연결됨",
        )
    }

    override suspend fun disconnect() {
        disconnected = true
        _snapshot.value = ConnectionSnapshot(mode = mode, message = "연결되지 않음")
    }

    override suspend fun send(command: RemoteCommand) {
        commands += command
    }

    override suspend fun sendText(text: String) = Unit
    override suspend fun launchApp(app: TvAppShortcut) = Unit
    override suspend fun pointer(event: PointerEvent) = Unit
}
