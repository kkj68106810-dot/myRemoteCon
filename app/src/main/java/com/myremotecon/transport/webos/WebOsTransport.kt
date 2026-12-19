package com.myremotecon.transport.webos

import com.myremotecon.domain.ExternalInput
import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.DeviceStore
import com.myremotecon.domain.PairingKind
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.RemoteTransport
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.protocol.webos.PointerFrames
import com.myremotecon.protocol.webos.SsapMessage
import com.myremotecon.protocol.webos.SsapMessages
import com.myremotecon.protocol.webos.WebOsButtons
import com.myremotecon.protocol.webos.WebOsInput
import com.myremotecon.transport.WakeOnLanSender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class WebOsTransport(
    private val store: DeviceStore,
    private val scope: CoroutineScope,
) : RemoteTransport {
    override val mode: TransportMode = TransportMode.WEBOS
    private val _snapshot = MutableStateFlow(ConnectionSnapshot(mode = mode))
    override val snapshot: StateFlow<ConnectionSnapshot> = _snapshot.asStateFlow()

    private val client = insecureClient()
    private val nextId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<SsapMessage>>()
    private var mainSocket: WebSocket? = null
    private var pointerSocket: WebSocket? = null
    private var current: RemoteDevice? = null
    private var userDisconnect = false
    private var reconnectJob: Job? = null
    private var muted = false
    private var registered = CompletableDeferred<String>()

    override suspend fun connect(device: RemoteDevice) {
        userDisconnect = false
        reconnectJob?.cancel()
        closeSockets()
        current = device
        val host = device.host ?: throw IllegalStateException("TV IP 주소가 없습니다")
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTING,
            mode = mode,
            device = device,
            message = "${device.name}에 연결 중",
        )
        registered = CompletableDeferred()
        val savedKey = device.clientKey ?: store.recentDevices().firstOrNull { it.id == device.id }?.clientKey
        try {
            openMain(host, preferSecure = true)
        } catch (_: Exception) {
            closeSockets()
            registered = CompletableDeferred()
            openMain(host, preferSecure = false)
        }
        sendRaw(SsapMessages.register(savedKey))
        if (savedKey.isNullOrBlank()) {
            _snapshot.value = _snapshot.value.copy(
                phase = ConnectionPhase.AWAITING_PAIRING,
                pairingKind = PairingKind.WEBOS_PROMPT,
                message = "TV 화면에서 연결 허용을 눌러 주세요",
            )
        }
        val clientKey = try {
            withTimeout(45_000) { registered.await() }
        } catch (e: Exception) {
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.ERROR,
                mode = mode,
                device = device,
                message = "LG TV 페어링이 완료되지 않았습니다. TV 화면의 허용 여부를 확인해 주세요",
            )
            throw e
        }
        val paired = device.copy(clientKey = clientKey, paired = true)
        current = paired
        store.save(paired)
        openPointerSocket()
        refreshMute()
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTED,
            mode = mode,
            device = paired,
            message = "연결됨",
            volumeMuted = muted,
        )
    }

    override suspend fun disconnect() {
        userDisconnect = true
        reconnectJob?.cancel()
        closeSockets()
        _snapshot.value = ConnectionSnapshot(mode = mode, message = "연결되지 않음")
    }

    override suspend fun send(command: RemoteCommand) {
        when (command) {
            RemoteCommand.POWER -> request(SsapMessages.TURN_OFF)
            RemoteCommand.MUTE -> {
                muted = !muted
                request(SsapMessages.SET_MUTE, SsapMessages.mutePayload(muted))
                _snapshot.value = _snapshot.value.copy(volumeMuted = muted)
            }
            RemoteCommand.VOLUME_UP -> request(SsapMessages.VOLUME_UP)
            RemoteCommand.VOLUME_DOWN -> request(SsapMessages.VOLUME_DOWN)
            RemoteCommand.CHANNEL_UP -> request(SsapMessages.CHANNEL_UP)
            RemoteCommand.CHANNEL_DOWN -> request(SsapMessages.CHANNEL_DOWN)
            RemoteCommand.PLAY_PAUSE -> sendPointer(PointerFrames.button(WebOsButtons.PLAY))
            RemoteCommand.REWIND -> request(SsapMessages.MEDIA_REWIND)
            RemoteCommand.FAST_FORWARD -> request(SsapMessages.MEDIA_FAST_FORWARD)
            RemoteCommand.INPUT -> openInputHub()
            RemoteCommand.HDMI_1, RemoteCommand.HDMI_2, RemoteCommand.HDMI_3, RemoteCommand.HDMI_4, RemoteCommand.TV -> {
                switchInput(WebOsInput.inputId(command) ?: throw IllegalStateException("입력 전환에 실패했습니다"))
            }
            else -> {
                val button = command.toWebOsButton()
                    ?: throw IllegalStateException("이 버튼은 LG webOS에서 지원되지 않습니다")
                sendPointer(PointerFrames.button(button))
            }
        }
    }

    override suspend fun sendText(text: String) {
        if (text.isEmpty()) return
        request(SsapMessages.INSERT_TEXT, SsapMessages.insertTextPayload(text, replace = false))
    }

    override suspend fun launchApp(app: TvAppShortcut) {
        val appId = app.webOsAppId ?: throw IllegalStateException("이 앱은 LG webOS에서 실행할 수 없습니다")
        request(SsapMessages.LAUNCH, SsapMessages.launchPayload(appId))
    }

    override suspend fun pointer(event: PointerEvent) {
        if (event.click) {
            sendPointer(PointerFrames.click())
            return
        }
        if (event.wheel != 0) {
            sendPointer(PointerFrames.scroll(0, event.wheel))
            return
        }
        if (event.dx != 0 || event.dy != 0) {
            sendPointer(PointerFrames.move(event.dx, event.dy, down = event.buttons))
        }
    }

    override suspend fun wake(device: RemoteDevice) {
        val mac = device.macAddress ?: throw IllegalStateException("MAC 주소를 먼저 저장해 주세요")
        withContext(Dispatchers.IO) { WakeOnLanSender.send(mac, device.host) }
    }

    override suspend fun listExternalInputs(): List<ExternalInput> {
        return try {
            val response = request(SsapMessages.GET_EXTERNAL_INPUT_LIST)
            WebOsInput.parse(response.payload)
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun switchInput(inputId: String) {
        try {
            val response = request(SsapMessages.SWITCH_INPUT, SsapMessages.switchInputPayload(inputId))
            if (!response.error.isNullOrBlank()) {
                openInputHub()
            }
        } catch (_: Exception) {
            openInputHub()
        }
    }

    override fun isHealthy(): Boolean {
        return _snapshot.value.phase == ConnectionPhase.CONNECTED && mainSocket != null
    }

    override fun close() {
        userDisconnect = true
        reconnectJob?.cancel()
        closeSockets()
    }

    private suspend fun openMain(host: String, preferSecure: Boolean) {
        val url = if (preferSecure) "wss://$host:3001" else "ws://$host:3000"
        val opened = CompletableDeferred<Unit>()
        val request = Request.Builder().url(url).build()
        mainSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMain(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) opened.completeExceptionally(t)
                if (!registered.isCompleted) registered.completeExceptionally(t)
                if (!userDisconnect && _snapshot.value.phase == ConnectionPhase.CONNECTED) {
                    scheduleReconnect()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!userDisconnect && _snapshot.value.phase == ConnectionPhase.CONNECTED) {
                    scheduleReconnect()
                }
            }
        })
        withTimeout(6_000) { opened.await() }
    }

    private fun handleMain(text: String) {
        val message = try {
            SsapMessages.parse(text)
        } catch (_: Exception) {
            return
        }
        message.id?.let { id -> pending.remove(id)?.complete(message) }
        when (message.type) {
            "registered" -> {
                val key = message.clientKey
                if (!key.isNullOrBlank() && !registered.isCompleted) {
                    registered.complete(key)
                }
            }
            "error" -> {
                if (!registered.isCompleted) {
                    registered.completeExceptionally(IllegalStateException(message.error ?: "LG TV가 연결을 거부했습니다"))
                }
            }
        }
    }

    private suspend fun openPointerSocket() {
        val response = request(SsapMessages.POINTER_SOCKET_URI)
        val path = response.socketPath ?: throw IllegalStateException("포인터 입력 소켓을 열지 못했습니다")
        val opened = CompletableDeferred<Unit>()
        pointerSocket = client.newWebSocket(Request.Builder().url(path).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) opened.completeExceptionally(t)
            }
        })
        withTimeout(6_000) { opened.await() }
    }

    private suspend fun request(uri: String, payload: Map<String, Any?>? = null): SsapMessage {
        val id = "req_${nextId.getAndIncrement()}"
        val deferred = CompletableDeferred<SsapMessage>()
        pending[id] = deferred
        sendRaw(SsapMessages.request(id, uri, payload))
        return withTimeout(8_000) { deferred.await() }
    }

    private fun sendRaw(text: String) {
        val socket = mainSocket ?: throw IllegalStateException("LG TV에 연결되어 있지 않습니다")
        if (!socket.send(text)) throw IllegalStateException("LG TV로 명령을 보내지 못했습니다")
    }

    private suspend fun openInputHub() {
        sendPointer(PointerFrames.button(WebOsButtons.INPUT_HUB))
    }

    private fun sendPointer(frame: String) {
        val socket = pointerSocket ?: throw IllegalStateException("포인터 입력 소켓이 열려 있지 않습니다")
        if (!socket.send(frame)) throw IllegalStateException("포인터 명령을 보내지 못했습니다")
    }

    private suspend fun refreshMute() {
        runCatching {
            val volume = request(SsapMessages.GET_VOLUME)
            muted = volume.payload["mute"] as? Boolean
                ?: volume.payload["muted"] as? Boolean
                ?: false
        }
    }

    private fun scheduleReconnect() {
        val device = current ?: return
        _snapshot.value = _snapshot.value.copy(phase = ConnectionPhase.RECONNECTING, message = "다시 연결하는 중")
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            var wait = 1_000L
            repeat(5) {
                if (userDisconnect) return@launch
                delay(wait)
                try {
                    connect(device)
                    return@launch
                } catch (_: Exception) {
                    wait = (wait * 2).coerceAtMost(8_000L)
                }
            }
            _snapshot.value = ConnectionSnapshot(
                phase = ConnectionPhase.ERROR,
                mode = mode,
                device = device,
                message = "LG TV 연결이 끊어졌습니다",
            )
        }
    }

    private fun closeSockets() {
        pending.values.forEach { it.cancel() }
        pending.clear()
        runCatching { pointerSocket?.close(1000, "bye") }
        runCatching { mainSocket?.close(1000, "bye") }
        pointerSocket = null
        mainSocket = null
    }

    private fun RemoteCommand.toWebOsButton(): String? = when (this) {
        RemoteCommand.DPAD_UP -> WebOsButtons.UP
        RemoteCommand.DPAD_DOWN -> WebOsButtons.DOWN
        RemoteCommand.DPAD_LEFT -> WebOsButtons.LEFT
        RemoteCommand.DPAD_RIGHT -> WebOsButtons.RIGHT
        RemoteCommand.DPAD_CENTER -> WebOsButtons.ENTER
        RemoteCommand.BACK -> WebOsButtons.BACK
        RemoteCommand.HOME -> WebOsButtons.HOME
        RemoteCommand.MENU -> WebOsButtons.MENU
        RemoteCommand.EXIT -> WebOsButtons.EXIT
        else -> null
    }

    companion object {
        fun insecureClient(): OkHttpClient {
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val ssl = SSLContext.getInstance("TLS")
            ssl.init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
            return OkHttpClient.Builder()
                .sslSocketFactory(ssl.socketFactory, trustAll)
                .hostnameVerifier { _, _ -> true }
                .pingInterval(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .build()
        }
    }
}
