package com.myremotecon.session

import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.DeviceStore
import com.myremotecon.domain.DiscoveryService
import com.myremotecon.domain.ExternalInput
import com.myremotecon.domain.PairingKind
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.RemoteTransport
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RemoteUiState(
    val connection: ConnectionSnapshot = ConnectionSnapshot(),
    val discovered: List<RemoteDevice> = emptyList(),
    val recent: List<RemoteDevice> = emptyList(),
    val discovering: Boolean = false,
    val pickerOpen: Boolean = false,
    val keyboardOpen: Boolean = false,
    val touchpadMode: Boolean = false,
    val pairingCode: String = "",
    val error: String? = null,
    val info: String? = null,
    val inputPickerOpen: Boolean = false,
    val externalInputs: List<ExternalInput> = emptyList(),
)

class RemoteSessionController(
    private val transports: Map<TransportMode, RemoteTransport>,
    private val discoveries: Map<TransportMode, DiscoveryService>,
    private val store: DeviceStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(
        RemoteUiState(
            connection = ConnectionSnapshot(mode = store.lastMode()),
            recent = store.recentDevices(),
        ),
    )
    val state: StateFlow<RemoteUiState> = _state.asStateFlow()

    private var observeJob: Job? = null
    private var activeMode: TransportMode = store.lastMode()

    init {
        observe(activeMode)
    }

    fun openPicker(open: Boolean) {
        _state.update { it.copy(pickerOpen = open, error = null) }
    }

    fun openKeyboard(open: Boolean) {
        _state.update { it.copy(keyboardOpen = open) }
    }

    fun openInputPicker(open: Boolean) {
        _state.update { it.copy(inputPickerOpen = open) }
        if (open && activeMode == TransportMode.WEBOS) {
            scope.launch {
                val inputs = runCatching {
                    transports.getValue(TransportMode.WEBOS).listExternalInputs()
                }.getOrDefault(emptyList())
                _state.update { it.copy(externalInputs = inputs) }
            }
        }
    }

    fun switchExternalInput(inputId: String) {
        scope.launch {
            try {
                transports.getValue(activeMode).switchInput(inputId)
                _state.update { it.copy(inputPickerOpen = false, info = "입력을 전환했습니다") }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "입력을 전환하지 못했습니다") }
            }
        }
    }

    fun toggleTouchpad() {
        _state.update { it.copy(touchpadMode = !it.touchpadMode) }
    }

    fun setPairingCode(code: String) {
        _state.update { it.copy(pairingCode = code.uppercase().filter { ch -> ch.isDigit() || ch in 'A'..'F' }.take(6)) }
    }

    fun clearBanner() {
        _state.update { it.copy(error = null, info = null) }
    }

    fun selectMode(mode: TransportMode) {
        if (mode == activeMode && _state.value.connection.phase == ConnectionPhase.CONNECTED) {
            _state.update { it.copy(pickerOpen = true) }
            return
        }
        scope.launch {
            disconnectInternal()
            activeMode = mode
            store.saveLastMode(mode)
            observe(mode)
            _state.update {
                it.copy(
                    connection = ConnectionSnapshot(mode = mode, message = "${mode.badge} 모드"),
                    discovered = emptyList(),
                    pickerOpen = true,
                    error = null,
                )
            }
        }
    }

    fun discover() {
        val mode = activeMode
        scope.launch {
            _state.update { it.copy(discovering = true, error = null) }
            val found = try {
                discoveries[mode]?.discover().orEmpty()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "기기를 찾지 못했습니다") }
                emptyList()
            }
            _state.update {
                it.copy(
                    discovering = false,
                    discovered = mergeDevices(found, store.recentDevices().filter { device -> device.mode == mode }),
                )
            }
        }
    }

    fun connect(device: RemoteDevice) {
        scope.launch {
            activeMode = device.mode
            store.saveLastMode(device.mode)
            observe(device.mode)
            _state.update {
                it.copy(
                    pickerOpen = false,
                    pairingCode = "",
                    error = null,
                    connection = ConnectionSnapshot(
                        phase = ConnectionPhase.CONNECTING,
                        mode = device.mode,
                        device = device,
                        message = "${device.name}에 연결 중",
                    ),
                )
            }
            try {
                transports.getValue(device.mode).connect(device)
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        error = e.message ?: "연결에 실패했습니다",
                        connection = it.connection.copy(
                            phase = ConnectionPhase.ERROR,
                            message = e.message ?: "연결에 실패했습니다",
                            technicalDetail = it.connection.technicalDetail
                                ?: "오류=${e.message ?: e.javaClass.simpleName}",
                        ),
                    )
                }
            }
        }
    }

    fun connectManual(mode: TransportMode, host: String, name: String? = null, mac: String? = null) {
        val trimmed = host.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(error = "IP 주소를 입력해 주세요") }
            return
        }
        val device = RemoteDevice(
            id = "${mode.name}:$trimmed",
            name = name?.ifBlank { null } ?: trimmed,
            mode = mode,
            host = trimmed,
            macAddress = mac?.ifBlank { null },
        )
        connect(device)
    }

    fun disconnect() {
        scope.launch { disconnectInternal() }
    }

    fun submitPairingCode() {
        val code = _state.value.pairingCode
        scope.launch {
            try {
                transports.getValue(activeMode).submitPairingCode(code)
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "페어링에 실패했습니다") }
            }
        }
    }

    fun send(command: RemoteCommand) {
        scope.launch {
            try {
                val snapshot = _state.value.connection
                if (command == RemoteCommand.POWER &&
                    snapshot.phase != ConnectionPhase.CONNECTED &&
                    snapshot.device?.macAddress != null
                ) {
                    transports.getValue(activeMode).wake(snapshot.device)
                    _state.update { it.copy(info = "Wake-on-LAN 패킷을 보냈습니다") }
                    return@launch
                }
                transports.getValue(activeMode).send(command)
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "명령을 보내지 못했습니다") }
            }
        }
    }

    fun sendText(text: String) {
        scope.launch {
            try {
                transports.getValue(activeMode).sendText(text)
                _state.update { it.copy(keyboardOpen = false, info = "텍스트를 전송했습니다") }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "텍스트를 보내지 못했습니다") }
            }
        }
    }

    fun launchApp(app: TvAppShortcut) {
        scope.launch {
            try {
                transports.getValue(activeMode).launchApp(app)
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "앱을 실행하지 못했습니다") }
            }
        }
    }

    fun pointer(event: PointerEvent) {
        scope.launch {
            try {
                transports.getValue(activeMode).pointer(event)
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "포인터 입력을 보내지 못했습니다") }
            }
        }
    }

    fun wakeCurrent() {
        val device = _state.value.connection.device ?: return
        scope.launch {
            try {
                transports.getValue(activeMode).wake(device)
                _state.update { it.copy(info = "Wake-on-LAN 패킷을 보냈습니다") }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "절전 해제에 실패했습니다") }
            }
        }
    }

    fun onAppBackground() {
        // Keep the active TV/Bluetooth session alive while the UI is not visible.
    }

    fun onAppForeground() {
        scope.launch { ensureHealthySession() }
    }

    suspend fun ensureHealthySession() {
        val snapshot = _state.value.connection
        val device = snapshot.device ?: return
        val transport = transports[snapshot.mode] ?: return
        if (snapshot.phase == ConnectionPhase.CONNECTED && transport.isHealthy()) {
            return
        }
        if (snapshot.phase == ConnectionPhase.AWAITING_PAIRING ||
            snapshot.phase == ConnectionPhase.CONNECTING
        ) {
            return
        }
        if (snapshot.phase == ConnectionPhase.CONNECTED ||
            snapshot.phase == ConnectionPhase.RECONNECTING ||
            snapshot.phase == ConnectionPhase.ERROR
        ) {
            runCatching { transport.connect(device) }
        }
    }

    fun close() {
        observeJob?.cancel()
    }

    fun saveMac(mac: String) {
        val current = _state.value.connection.device ?: return
        val updated = current.copy(macAddress = mac.trim().ifBlank { null })
        store.save(updated)
        _state.update {
            it.copy(
                connection = it.connection.copy(device = updated),
                recent = store.recentDevices(),
                info = "MAC 주소를 저장했습니다",
            )
        }
    }

    private fun observe(mode: TransportMode) {
        observeJob?.cancel()
        val transport = transports[mode] ?: return
        observeJob = scope.launch {
            transport.snapshot.collect { snapshot ->
                if (snapshot.phase == ConnectionPhase.CONNECTED && snapshot.device != null) {
                    store.save(snapshot.device.copy(lastConnectedAt = System.currentTimeMillis(), paired = true))
                }
                _state.update {
                    it.copy(
                        connection = snapshot.copy(mode = mode),
                        recent = store.recentDevices(),
                        error = when (snapshot.phase) {
                            ConnectionPhase.ERROR -> snapshot.message
                            ConnectionPhase.CONNECTED, ConnectionPhase.AWAITING_PAIRING -> null
                            else -> it.error
                        },
                    )
                }
            }
        }
    }

    private suspend fun disconnectInternal() {
        transports.values.forEach { runCatching { it.disconnect() } }
        _state.update {
            it.copy(
                connection = ConnectionSnapshot(mode = activeMode, message = "연결되지 않음"),
                pairingCode = "",
            )
        }
    }

    private fun mergeDevices(discovered: List<RemoteDevice>, recent: List<RemoteDevice>): List<RemoteDevice> {
        val map = linkedMapOf<String, RemoteDevice>()
        (recent + discovered).forEach { device ->
            val existing = map[device.id]
            map[device.id] = if (existing == null) device else existing.copy(
                name = device.name.ifBlank { existing.name },
                host = device.host ?: existing.host,
                macAddress = device.macAddress ?: existing.macAddress,
                clientKey = device.clientKey ?: existing.clientKey,
                paired = existing.paired || device.paired,
            )
        }
        return map.values.toList()
    }
}
