package com.myremotecon.transport.androidtv

import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.protocol.androidtv.RemoteKeyCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class AndroidTvLoopbackTest {
    private lateinit var tv: FakeAndroidTv
    private lateinit var scope: CoroutineScope
    private lateinit var transport: AndroidTvTransport

    @Before
    fun setUp() {
        tv = FakeAndroidTv()
        tv.startServer()
        val dir = Files.createTempDirectory("myremotecon-cert").toFile()
        val store = ClientCertificateStore(File(dir, "client.p12"), "myRemoteCon-loopback")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        transport = AndroidTvTransport(store, scope, tv.remotePort, tv.pairPort)
    }

    @After
    fun tearDown() {
        transport.close()
        scope.cancel()
        tv.stop()
    }

    @Test
    fun unpairedRemoteCloseStartsPairingThenInjectsKey() = runBlocking {
        val device = RemoteDevice(
            id = "ANDROID_TV:127.0.0.1",
            name = "Fake TV",
            mode = TransportMode.ANDROID_TV,
            host = "127.0.0.1",
            port = tv.remotePort,
        )
        transport.connect(device)
        val pairing = withTimeout(8_000) {
            transport.snapshot.first { it.phase == ConnectionPhase.AWAITING_PAIRING || it.phase == ConnectionPhase.ERROR }
        }
        assertEquals(ConnectionPhase.AWAITING_PAIRING, pairing.phase)
        withTimeout(2_000) {
            while (tv.pairingCode.length != 6) delay(20)
        }
        assertTrue(tv.pairingCode.length == 6)
        assertTrue(tv.presentedClientCerts.isNotEmpty())

        transport.submitPairingCode(tv.pairingCode)
        val connected = withTimeout(8_000) {
            transport.snapshot.first { it.phase == ConnectionPhase.CONNECTED || it.phase == ConnectionPhase.ERROR }
        }
        assertEquals(ConnectionPhase.CONNECTED, connected.phase)

        transport.send(RemoteCommand.HOME)
        withTimeout(4_000) {
            while (!tv.injectedKeys.contains(RemoteKeyCode.HOME)) delay(20)
        }
        assertEquals(RemoteKeyCode.HOME, tv.injectedKeys.last())
        assertTrue(tv.presentedClientCerts.size >= 2)
    }
}
