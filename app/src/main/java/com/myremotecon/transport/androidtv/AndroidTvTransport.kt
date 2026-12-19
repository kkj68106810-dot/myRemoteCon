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
import com.myremotecon.protocol.androidtv.HostSelector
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
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.coroutines.withTimeout
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSocket

class AndroidTvTransport(
    private val certificates: ClientCertificateStore,
    private val scope: CoroutineScope,
    private val remotePortOverride: Int? = null,
    private val pairPortOverride: Int? = null,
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
    private var handshakeReady: CompletableDeferred<Unit>? = null
    private var sessionEstablished = false

    override suspend fun connect(device: RemoteDevice) {
        userDisconnect = false
        sessionEstablished = false
        current = device
        reconnectJob?.cancel()
        closeRemote()
        closePairing()
        val host = HostSelector.normalize(device.host)
            ?: throw fail("주소 확인", device, null, null, IllegalStateException("TV IP 주소가 없습니다"))
        val remotePort = remotePort(device)
        publish(
            phase = ConnectionPhase.CONNECTING,
            device = device.copy(host = host),
            message = "${device.name}에 연결 중",
            stage = "원격 연결",
            detail = "대상=$host:$remotePort",
        )
        try {
            openRemote(host, remotePort, waitForHandshake = true)
        } catch (remoteError: Exception) {
            closeRemote()
            startPairing(device.copy(host = host), host, remoteError)
        }
    }

    override suspend fun submitPairingCode(code: String) {
        val device = current ?: throw IllegalStateException("페어링할 TV가 없습니다")
        val host = HostSelector.normalize(device.host) ?: throw IllegalStateException("TV IP 주소가 없습니다")
        val ssl = pairingSocket ?: throw IllegalStateException("페어링 연결이 없습니다")
        val pairPort = pairPort(device)
        publish(
            phase = ConnectionPhase.CONNECTING,
            device = device,
            message = "페어링 코드를 확인하는 중",
            stage = "페어링 비밀값",
            detail = "대상=$host:$pairPort",
        )
        try {
            val serverCert = ssl.session.peerCertificates.first() as X509Certificate
            val result = PairingSecret.compute(certificates.certificate(), serverCert, code)
            if (!result.checksumMatches) {
                throw IllegalArgumentException("페어링 코드가 올바르지 않습니다. TV 화면의 코드를 다시 확인해 주세요")
            }
            withContext(Dispatchers.IO) {
                writeFrame(pairingOutput ?: throw IllegalStateException("페어링 연결이 없습니다"), PoloMessages.secret(result.secret))
                val response = PoloMessages.parse(
                    Framing.readFrame(pairingInput ?: throw IllegalStateException("페어링 연결이 없습니다")),
                )
                if (response.status != PoloStatus.OK || response.payload != PoloPayload.SECRET_ACK) {
                    throw IllegalStateException("TV가 페어링을 거부했습니다. 코드를 다시 입력해 주세요")
                }
            }
            closePairing()
            openRemote(host, remotePort(device), waitForHandshake = true)
            current = device.copy(paired = true, host = host)
        } catch (e: Exception) {
            throw fail("페어링 비밀값", device, host, pairPort, e)
        }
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

    override fun isHealthy(): Boolean {
        val ssl = socket ?: return false
        return sessionEstablished &&
            _snapshot.value.phase == ConnectionPhase.CONNECTED &&
            ssl.isConnected &&
            !ssl.isClosed
    }

    override fun close() {
        userDisconnect = true
        reconnectJob?.cancel()
        closePairing()
        closeRemote()
    }

    private suspend fun startPairing(device: RemoteDevice, host: String, cause: Exception) {
        val pairPort = pairPort(device)
        publish(
            phase = ConnectionPhase.CONNECTING,
            device = device,
            message = "TV 페어링을 시작하는 중",
            stage = "페어링 TLS",
            detail = "대상=$host:$pairPort · 원격 실패=${cause.message ?: cause.javaClass.simpleName}",
        )
        try {
            withContext(Dispatchers.IO) {
                val ssl = connectTls(host, pairPort)
                pairingSocket = ssl
                pairingInput = ssl.inputStream
                pairingOutput = ssl.outputStream
                ssl.soTimeout = 12_000
                writeFrame(pairingOutput!!, PoloMessages.pairingRequest("myRemoteCon"))
                expectPayload(pairingInput!!, PoloPayload.PAIRING_REQUEST_ACK)
                writeFrame(pairingOutput!!, PoloMessages.options())
                expectPayload(pairingInput!!, PoloPayload.OPTIONS)
                writeFrame(pairingOutput!!, PoloMessages.configuration())
                expectPayload(pairingInput!!, PoloPayload.CONFIGURATION_ACK)
                ssl.soTimeout = 0
            }
            publish(
                phase = ConnectionPhase.AWAITING_PAIRING,
                device = device,
                pairingKind = PairingKind.ANDROID_TV_CODE,
                message = "TV 화면의 6자리 코드를 입력해 주세요",
                stage = "페어링 코드 대기",
                detail = "대상=$host:$pairPort",
            )
        } catch (e: Exception) {
            closePairing()
            throw fail("페어링", device, host, pairPort, e, cause)
        }
    }

    private suspend fun openRemote(host: String, port: Int, waitForHandshake: Boolean) {
        handshakeReady = CompletableDeferred()
        withContext(Dispatchers.IO) {
            val ssl = connectTls(host, port)
            socket = ssl
            input = ssl.inputStream
            output = ssl.outputStream
        }
        startReader()
        if (waitForHandshake) {
            try {
                withTimeout(8_000) { handshakeReady?.await() }
            } catch (e: Exception) {
                closeRemote()
                throw IllegalStateException("원격 핸드셰이크 실패: ${e.message ?: e.javaClass.simpleName}", e)
            }
        }
        sessionEstablished = true
        publish(
            phase = ConnectionPhase.CONNECTED,
            device = current,
            message = "연결됨",
            stage = "원격 연결됨",
            detail = "대상=$host:$port",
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
            } catch (e: Exception) {
                handshakeReady?.completeExceptionally(e)
                if (!userDisconnect) {
                    if (sessionEstablished) {
                        scheduleReconnect()
                    } else if (_snapshot.value.phase != ConnectionPhase.AWAITING_PAIRING) {
                        // The connect() caller decides whether to start pairing.
                    }
                }
            }
        }
    }

    private suspend fun handleRemote(message: com.myremotecon.protocol.androidtv.RemoteIncoming) {
        when (message.type) {
            RemoteIncomingType.CONFIGURE -> {
                activeFeatures = RemoteFeature.CLIENT_FEATURES and message.features.let {
                    if (it == 0) RemoteFeature.CLIENT_FEATURES else it
                }
                sendPayload(RemoteMessages.configure(activeFeatures))
                val device = current
                if (device != null && !message.model.isNullOrBlank()) {
                    current = device.copy(name = message.model)
                }
            }
            RemoteIncomingType.SET_ACTIVE -> {
                sendPayload(RemoteMessages.setActive(activeFeatures))
                handshakeReady?.complete(Unit)
            }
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
                handshakeReady?.complete(Unit)
                if (sessionEstablished) {
                    _snapshot.value = _snapshot.value.copy(
                        tvOn = message.started,
                        phase = ConnectionPhase.CONNECTED,
                        message = "연결됨",
                    )
                }
            }
            RemoteIncomingType.SET_VOLUME -> {
                _snapshot.value = _snapshot.value.copy(volumeMuted = message.volumeMuted)
            }
            RemoteIncomingType.ERROR -> {
                handshakeReady?.completeExceptionally(IllegalStateException("TV가 오류를 반환했습니다"))
                _snapshot.value = _snapshot.value.copy(
                    phase = ConnectionPhase.ERROR,
                    message = "TV가 오류를 반환했습니다",
                    stage = "원격 오류",
                )
            }
            else -> Unit
        }
    }

    private fun scheduleReconnect() {
        val device = current ?: return
        val host = HostSelector.normalize(device.host) ?: return
        publish(
            phase = ConnectionPhase.RECONNECTING,
            device = device,
            message = "다시 연결하는 중",
            stage = "재연결",
            detail = "대상=$host:${remotePort(device)}",
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            var delayMs = 1_000L
            repeat(6) {
                if (userDisconnect) return@launch
                delay(delayMs)
                try {
                    closeRemote()
                    openRemote(host, remotePort(device), waitForHandshake = true)
                    return@launch
                } catch (e: Exception) {
                    delayMs = (delayMs * 2).coerceAtMost(8_000L)
                    publish(
                        phase = ConnectionPhase.RECONNECTING,
                        device = device,
                        message = "다시 연결하는 중",
                        stage = "재연결",
                        detail = "대상=$host:${remotePort(device)} · ${e.message ?: e.javaClass.simpleName}",
                    )
                }
            }
            try {
                startPairing(device, host, IllegalStateException("원격 재연결에 실패했습니다"))
            } catch (e: Exception) {
                fail("재연결", device, host, remotePort(device), e)
            }
        }
    }

    private suspend fun sendPayload(payload: ByteArray) {
        val stream = output ?: throw IllegalStateException("TV에 연결되어 있지 않습니다")
        withContext(Dispatchers.IO) {
            writeMutex.withLock { writeFrame(stream, payload) }
        }
    }

    private fun connectTls(host: String, port: Int): SSLSocket {
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), 8_000)
        val ssl = certificates.sslContext().socketFactory.createSocket(raw, host, port, true) as SSLSocket
        ssl.useClientMode = true
        ssl.enabledProtocols = arrayOf("TLSv1.2")
        ssl.soTimeout = 12_000
        ssl.startHandshake()
        if (ssl.session.localCertificates.isNullOrEmpty()) {
            ssl.close()
            throw IllegalStateException("클라이언트 인증서가 TLS 핸드셰이크에 포함되지 않았습니다")
        }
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
        handshakeReady?.cancel()
        handshakeReady = null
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

    private fun remotePort(device: RemoteDevice): Int =
        remotePortOverride ?: device.port?.takeIf { it > 0 } ?: REMOTE_PORT

    private fun pairPort(device: RemoteDevice): Int {
        pairPortOverride?.let { return it }
        val remote = remotePort(device)
        return if (remote == REMOTE_PORT) PAIR_PORT else remote + 1
    }

    private fun publish(
        phase: ConnectionPhase,
        device: RemoteDevice?,
        message: String,
        pairingKind: PairingKind = PairingKind.NONE,
        stage: String? = null,
        detail: String? = null,
    ) {
        _snapshot.value = ConnectionSnapshot(
            phase = phase,
            mode = mode,
            device = device,
            message = message,
            pairingKind = pairingKind,
            stage = stage,
            technicalDetail = detail,
        )
    }

    private fun fail(
        stage: String,
        device: RemoteDevice?,
        host: String?,
        port: Int?,
        error: Exception,
        cause: Exception? = null,
    ): IllegalStateException {
        val target = if (host != null && port != null) "$host:$port" else device?.host ?: "-"
        val detail = buildString {
            append("단계=$stage · 대상=$target · 오류=${error.message ?: error.javaClass.simpleName}")
            if (cause != null) append(" · 이전=${cause.message ?: cause.javaClass.simpleName}")
        }
        val wrapped = IllegalStateException("Android TV 연결 실패 ($stage): ${error.message ?: error.javaClass.simpleName}", error)
        publish(
            phase = ConnectionPhase.ERROR,
            device = device,
            message = wrapped.message ?: "연결에 실패했습니다",
            stage = stage,
            detail = detail,
        )
        return wrapped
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
