package com.myremotecon.transport.androidtv

import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.PairingKind
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.RemoteTransport
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.protocol.Framing
import com.myremotecon.protocol.androidtv.PairingSecret
import com.myremotecon.protocol.androidtv.PoloMessages
import com.myremotecon.protocol.androidtv.PoloPayload
import com.myremotecon.protocol.androidtv.PoloStatus
import com.myremotecon.protocol.androidtv.RemoteDirection
import com.myremotecon.protocol.androidtv.RemoteFeature
import com.myremotecon.protocol.androidtv.RemoteIncomingType
import com.myremotecon.protocol.androidtv.RemoteKeyCode
import com.myremotecon.protocol.androidtv.RemoteMessages
import com.myremotecon.transport.WakeOnLanSender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSocket

class AndroidTvTransport(
    private val certificates: ClientCertificateStore,
    private val scope: CoroutineScope,
) : RemoteTransport {
    override val mode: TransportMode = TransportMode.ANDROID_TV
    private val _snapshot = MutableStateFlow(ConnectionSnapshot(mode = mode))
    override val snapshot: StateFlow<ConnectionSnapshot> = _snapshot.asStateFlow()

    private val writeMutex = Mutex()
    private var socket: SSLSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var readerJob: Job? = null
    private var reconnectJob: Job? = null
    private var current: RemoteDevice? = null
    private var userDisconnect = false
    private var imeCounter = 0
    private var fieldCounter = 0
    private var activeFeatures = RemoteFeature.CLIENT_FEATURES
    private var pairingSocket: SSLSocket? = null
    private var pairingInput: InputStream? = null
    private var pairingOutput: OutputStream? = null

    override suspend fun connect(device: RemoteDevice) {
        userDisconnect = false
        current = device
        reconnectJob?.cancel()
        closeRemote()
        val host = device.host ?: throw IllegalStateException("TV IP 주소가 없습니다")
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTING,
            mode = mode,
            device = device,
            message = "${device.name}에 연결 중",
        )
        try {
            openRemote(host)
        } catch (e: Exception) {
            startPairing(device, host, e)
        }
    }

    override suspend fun submitPairingCode(code: String) {
        val device = current ?: throw IllegalStateException("페어링할 TV가 없습니다")
        val host = device.host ?: throw IllegalStateException("TV IP 주소가 없습니다")
        val ssl = pairingSocket ?: throw IllegalStateException("페어링 연결이 없습니다")
        val serverCert = ssl.session.peerCertificates.first() as X509Certificate
        val result = PairingSecret.compute(certificates.certificate(), serverCert, code)
        if (!result.checksumMatches) {
            throw IllegalArgumentException("페어링 코드가 올바르지 않습니다. TV 화면의 코드를 다시 확인해 주세요")
        }
        withContext(Dispatchers.IO) {
            writeFrame(pairingOutput ?: throw IllegalStateException("페어링 연결이 없습니다"), PoloMessages.secret(result.secret))
            val response = PoloMessages.parse(Framing.readFrame(pairingInput ?: throw IllegalStateException("페어링 연결이 없습니다")))
            if (response.status != PoloStatus.OK || response.payload != PoloPayload.SECRET_ACK) {
                throw IllegalStateException("TV가 페어링을 거부했습니다. 코드를 다시 입력해 주세요")
            }
        }
        closePairing()
        openRemote(host)
        current = device.copy(paired = true)
    }

    override suspend fun disconnect() {
        userDisconnect = true
        reconnectJob?.cancel()
        closePairing()
        closeRemote()
        _snapshot.value = ConnectionSnapshot(mode = mode, message = "연결되지 않음")
    }

    override suspend fun send(command: RemoteCommand) {
        val key = command.toAndroidKey() ?: throw IllegalStateException("이 버튼은 Android TV에서 지원되지 않습니다")
        sendPayload(RemoteMessages.keyInject(key, RemoteDirection.SHORT))
    }

    override suspend fun sendText(text: String) {
        if (text.isEmpty()) return
        sendPayload(RemoteMessages.imeBatchEdit(text, imeCounter, fieldCounter))
    }

    override suspend fun launchApp(app: TvAppShortcut) {
        val link = app.androidTvLink ?: throw IllegalStateException("이 앱은 Android TV에서 실행할 수 없습니다")
        sendPayload(RemoteMessages.appLink(link))
    }

    override suspend fun pointer(event: PointerEvent) {
        val command = when {
            event.click -> RemoteCommand.DPAD_CENTER
            event.dx > 12 -> RemoteCommand.DPAD_RIGHT
            event.dx < -12 -> RemoteCommand.DPAD_LEFT
            event.dy > 12 -> RemoteCommand.DPAD_DOWN
            event.dy < -12 -> RemoteCommand.DPAD_UP
            else -> return
        }
        send(command)
    }

    override suspend fun wake(device: RemoteDevice) {
        val mac = device.macAddress ?: throw IllegalStateException("MAC 주소를 먼저 저장해 주세요")
        withContext(Dispatchers.IO) { WakeOnLanSender.send(mac, device.host) }
    }

    override fun close() {
        userDisconnect = true
        reconnectJob?.cancel()
        closePairing()
        closeRemote()
    }

    private suspend fun startPairing(device: RemoteDevice, host: String, cause: Exception) {
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.AWAITING_PAIRING,
            mode = mode,
            device = device,
            pairingKind = PairingKind.ANDROID_TV_CODE,
            message = "TV 화면의 6자리 코드를 입력해 주세요",
        )
        try {
            withContext(Dispatchers.IO) {
                val ssl = connectTls(host, PAIR_PORT)
                pairingSocket = ssl
                pairingInput = ssl.inputStream
                pairingOutput = ssl.outputStream
                writeFrame(pairingOutput!!, PoloMessages.pairingRequest("myRemoteCon"))
                expectPayload(pairingInput!!, PoloPayload.PAIRING_REQUEST_ACK)
                writeFrame(pairingOutput!!, PoloMessages.options())
                expectPayload(pairingInput!!, PoloPayload.OPTIONS)
                writeFrame(pairingOutput!!, PoloMessages.configuration())
                expectPayload(pairingInput!!, PoloPayload.CONFIGURATION_ACK)
            }
        } catch (e: Exception) {
            closePairing()
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.ERROR,
                mode = mode,
                device = device,
                message = "Android TV에 연결하지 못했습니다: ${e.message ?: cause.message}",
            )
            throw e
        }
    }

    private suspend fun openRemote(host: String) {
        withContext(Dispatchers.IO) {
            val ssl = connectTls(host, REMOTE_PORT)
            socket = ssl
            input = ssl.inputStream
            output = ssl.outputStream
        }
        startReader()
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTED,
            mode = mode,
            device = current,
            message = "연결됨",
        )
    }

    private fun startReader() {
        readerJob?.cancel()
        readerJob = scope.launch(Dispatchers.IO) {
            val stream = input ?: return@launch
            try {
                while (isActive) {
                    val frame = Framing.readFrame(stream)
                    handleRemote(RemoteMessages.parse(frame))
                }
            } catch (_: Exception) {
                if (!userDisconnect) scheduleReconnect()
            }
        }
    }

    private suspend fun handleRemote(message: com.myremotecon.protocol.androidtv.RemoteIncoming) {
        when (message.type) {
            RemoteIncomingType.CONFIGURE -> {
                activeFeatures = RemoteFeature.CLIENT_FEATURES and message.features.let { if (it == 0) RemoteFeature.CLIENT_FEATURES else it }
                sendPayload(RemoteMessages.configure(activeFeatures))
                val device = current
                if (device != null && !message.model.isNullOrBlank()) {
                    current = device.copy(name = message.model)
                    _snapshot.value = _snapshot.value.copy(device = current)
                }
            }
            RemoteIncomingType.SET_ACTIVE -> sendPayload(RemoteMessages.setActive(activeFeatures))
            RemoteIncomingType.PING_REQUEST -> sendPayload(RemoteMessages.pingResponse(message.pingValue))
            RemoteIncomingType.IME_KEY_INJECT -> {
                imeCounter = message.imeCounter
                fieldCounter = message.fieldCounter
            }
            RemoteIncomingType.IME_SHOW_REQUEST -> fieldCounter = message.fieldCounter
            RemoteIncomingType.IME_BATCH_EDIT -> {
                if (imeCounter == 0) imeCounter = message.imeCounter
                if (fieldCounter == 0) fieldCounter = message.fieldCounter
            }
            RemoteIncomingType.START -> {
                _snapshot.value = _snapshot.value.copy(tvOn = message.started, phase = ConnectionPhase.CONNECTED, message = "연결됨")
            }
            RemoteIncomingType.SET_VOLUME -> {
                _snapshot.value = _snapshot.value.copy(volumeMuted = message.volumeMuted)
            }
            RemoteIncomingType.ERROR -> {
                _snapshot.value = _snapshot.value.copy(phase = ConnectionPhase.ERROR, message = "TV가 오류를 반환했습니다")
            }
            else -> Unit
        }
    }

    private fun scheduleReconnect() {
        val device = current ?: return
        _snapshot.value = _snapshot.value.copy(phase = ConnectionPhase.RECONNECTING, message = "다시 연결하는 중")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            var delayMs = 1_000L
            repeat(6) {
                if (userDisconnect) return@launch
                delay(delayMs)
                try {
                    closeRemote()
                    openRemote(device.host ?: return@launch)
                    return@launch
                } catch (_: Exception) {
                    delayMs = (delayMs * 2).coerceAtMost(8_000L)
                }
            }
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.ERROR,
                mode = mode,
                device = device,
                message = "Android TV 연결이 끊어졌습니다",
            )
        }
    }

    private suspend fun sendPayload(payload: ByteArray) {
        val stream = output ?: throw IllegalStateException("TV에 연결되어 있지 않습니다")
        withContext(Dispatchers.IO) {
            writeMutex.withLock { writeFrame(stream, payload) }
        }
    }

    private fun connectTls(host: String, port: Int): SSLSocket {
        val factory = certificates.sslContext().socketFactory
        val ssl = factory.createSocket(host, port) as SSLSocket
        ssl.soTimeout = 12_000
        ssl.startHandshake()
        ssl.soTimeout = 0
        return ssl
    }

    private fun writeFrame(output: OutputStream, payload: ByteArray) {
        output.write(Framing.encode(payload))
        output.flush()
    }

    private fun expectPayload(input: InputStream, expected: PoloPayload) {
        val message = PoloMessages.parse(Framing.readFrame(input))
        if (message.status != PoloStatus.OK) {
            throw IllegalStateException("페어링 상태 코드 ${message.status}")
        }
        if (message.payload != expected) {
            throw IllegalStateException("예상하지 못한 페어링 응답: ${message.payload}")
        }
    }

    private fun closeRemote() {
        readerJob?.cancel()
        readerJob = null
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    private fun closePairing() {
        runCatching { pairingSocket?.close() }
        pairingSocket = null
        pairingInput = null
        pairingOutput = null
    }

    private fun RemoteCommand.toAndroidKey(): Int? = when (this) {
        RemoteCommand.POWER -> RemoteKeyCode.POWER
        RemoteCommand.MUTE -> RemoteKeyCode.MUTE
        RemoteCommand.DPAD_UP -> RemoteKeyCode.DPAD_UP
        RemoteCommand.DPAD_DOWN -> RemoteKeyCode.DPAD_DOWN
        RemoteCommand.DPAD_LEFT -> RemoteKeyCode.DPAD_LEFT
        RemoteCommand.DPAD_RIGHT -> RemoteKeyCode.DPAD_RIGHT
        RemoteCommand.DPAD_CENTER -> RemoteKeyCode.DPAD_CENTER
        RemoteCommand.BACK -> RemoteKeyCode.BACK
        RemoteCommand.HOME -> RemoteKeyCode.HOME
        RemoteCommand.MENU -> RemoteKeyCode.MENU
        RemoteCommand.EXIT -> RemoteKeyCode.BACK
        RemoteCommand.VOLUME_UP -> RemoteKeyCode.VOLUME_UP
        RemoteCommand.VOLUME_DOWN -> RemoteKeyCode.VOLUME_DOWN
        RemoteCommand.CHANNEL_UP -> RemoteKeyCode.CHANNEL_UP
        RemoteCommand.CHANNEL_DOWN -> RemoteKeyCode.CHANNEL_DOWN
        RemoteCommand.PLAY_PAUSE -> RemoteKeyCode.MEDIA_PLAY_PAUSE
        RemoteCommand.REWIND -> RemoteKeyCode.MEDIA_REWIND
        RemoteCommand.FAST_FORWARD -> RemoteKeyCode.MEDIA_FAST_FORWARD
    }

    companion object {
        const val PAIR_PORT = 6467
        const val REMOTE_PORT = 6466
    }
}
