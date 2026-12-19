package com.myremotecon.transport.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.ConnectionSnapshot
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.RemoteTransport
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.protocol.hid.HidConsumer
import com.myremotecon.protocol.hid.HidDescriptor
import com.myremotecon.protocol.hid.HidKeyboard
import com.myremotecon.protocol.hid.HidReports
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors

class BluetoothHidTransport(
    context: Context,
    @Suppress("unused") private val scope: CoroutineScope,
) : RemoteTransport {
    override val mode: TransportMode = TransportMode.BLUETOOTH
    private val appContext = context.applicationContext
    private val _snapshot = MutableStateFlow(ConnectionSnapshot(mode = mode))
    override val snapshot: StateFlow<ConnectionSnapshot> = _snapshot.asStateFlow()

    private val executor = Executors.newSingleThreadExecutor()
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var registered = false
    private var profileReady = CompletableDeferred<BluetoothHidDevice?>()

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            this@BluetoothHidTransport.registered = registered
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (device == null) return
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    _snapshot.value = ConnectionSnapshot(
                        phase = ConnectionPhase.CONNECTED,
                        mode = mode,
                        device = device.toRemote(),
                        message = "연결됨",
                    )
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    _snapshot.value = _snapshot.value.copy(
                        phase = ConnectionPhase.CONNECTING,
                        message = "블루투스 연결 중",
                    )
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (_snapshot.value.device?.bluetoothAddress == device.address) {
                        host = null
                        _snapshot.value = ConnectionSnapshot(mode = mode, message = "블루투스 연결이 끊어졌습니다")
                    }
                }
            }
        }
    }

    fun availabilityMessage(): String? {
        val adapter = adapter() ?: return "이 기기는 블루투스를 지원하지 않습니다"
        if (!adapter.isEnabled) return "블루투스가 꺼져 있습니다. 설정에서 블루투스를 켜 주세요"
        if (!hasConnectPermission()) return "블루투스 권한이 필요합니다"
        return null
    }

    @SuppressLint("MissingPermission")
    fun bondedDevices(): List<RemoteDevice> {
        val adapter = adapter() ?: return emptyList()
        if (!hasConnectPermission()) return emptyList()
        return adapter.bondedDevices.orEmpty().map { it.toRemote() }
    }

    suspend fun ensureProfile(): BluetoothHidDevice {
        availabilityMessage()?.let { throw IllegalStateException(it) }
        hid?.let { return it }
        if (profileReady.isCompleted) profileReady = CompletableDeferred()
        val adapter = adapter() ?: throw IllegalStateException("이 기기는 블루투스를 지원하지 않습니다")
        val requested = adapter.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HID_DEVICE) {
                    val device = proxy as BluetoothHidDevice
                    hid = device
                    if (!profileReady.isCompleted) profileReady.complete(device)
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                hid = null
                registered = false
            }
        }, BluetoothProfile.HID_DEVICE)
        if (!requested) {
            throw IllegalStateException("이 기기의 OS 또는 제조사 펌웨어가 Bluetooth HID 장치 모드를 지원하지 않습니다")
        }
        val proxy = withTimeout(5_000) { profileReady.await() }
            ?: throw IllegalStateException("이 기기의 OS 또는 제조사 펌웨어가 Bluetooth HID 장치 모드를 지원하지 않습니다")
        register(proxy)
        return proxy
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(device: RemoteDevice) {
        val address = device.bluetoothAddress ?: throw IllegalStateException("블루투스 주소가 없습니다")
        val proxy = ensureProfile()
        val adapter = adapter() ?: throw IllegalStateException("블루투스를 사용할 수 없습니다")
        val remote = adapter.getRemoteDevice(address)
        _snapshot.value = ConnectionSnapshot(
            phase = ConnectionPhase.CONNECTING,
            mode = mode,
            device = device,
            message = "${device.name}에 연결 중",
        )
        val started = proxy.connect(remote)
        if (!started) {
            throw IllegalStateException("블루투스 연결을 시작하지 못했습니다. TV가 이 휴대전화를 기억하는지 확인해 주세요")
        }
        host = remote
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() {
        val proxy = hid
        val device = host
        if (proxy != null && device != null && hasConnectPermission()) {
            proxy.disconnect(device)
        }
        host = null
        _snapshot.value = ConnectionSnapshot(mode = mode, message = "연결되지 않음")
    }

    override suspend fun send(command: RemoteCommand) {
        when (command) {
            RemoteCommand.DPAD_UP -> tapKeyboard(HidKeyboard.KEY_UP)
            RemoteCommand.DPAD_DOWN -> tapKeyboard(HidKeyboard.KEY_DOWN)
            RemoteCommand.DPAD_LEFT -> tapKeyboard(HidKeyboard.KEY_LEFT)
            RemoteCommand.DPAD_RIGHT -> tapKeyboard(HidKeyboard.KEY_RIGHT)
            RemoteCommand.DPAD_CENTER -> tapKeyboard(HidKeyboard.KEY_ENTER)
            RemoteCommand.BACK -> tapConsumer(HidConsumer.BACK)
            RemoteCommand.HOME -> tapConsumer(HidConsumer.HOME)
            RemoteCommand.MENU -> tapConsumer(HidConsumer.MENU)
            RemoteCommand.EXIT -> tapKeyboard(HidKeyboard.KEY_ESCAPE)
            RemoteCommand.POWER -> tapConsumer(HidConsumer.POWER)
            RemoteCommand.MUTE -> tapConsumer(HidConsumer.MUTE)
            RemoteCommand.VOLUME_UP -> tapConsumer(HidConsumer.VOLUME_UP)
            RemoteCommand.VOLUME_DOWN -> tapConsumer(HidConsumer.VOLUME_DOWN)
            RemoteCommand.CHANNEL_UP -> tapConsumer(HidConsumer.CHANNEL_UP)
            RemoteCommand.CHANNEL_DOWN -> tapConsumer(HidConsumer.CHANNEL_DOWN)
            RemoteCommand.PLAY_PAUSE -> tapConsumer(HidConsumer.PLAY_PAUSE)
            RemoteCommand.REWIND -> tapConsumer(HidConsumer.REWIND)
            RemoteCommand.FAST_FORWARD -> tapConsumer(HidConsumer.FAST_FORWARD)
            RemoteCommand.INPUT -> tapConsumer(HidConsumer.MEDIA_SELECT)
            RemoteCommand.HDMI_1, RemoteCommand.HDMI_2, RemoteCommand.HDMI_3, RemoteCommand.HDMI_4, RemoteCommand.TV -> {
                throw IllegalStateException("직접 HDMI 전환은 Wi-Fi 모드가 필요합니다")
            }
        }
    }

    override suspend fun switchInput(inputId: String) {
        throw IllegalStateException("직접 HDMI 전환은 Wi-Fi 모드가 필요합니다")
    }

    override suspend fun sendText(text: String) {
        if (HidReports.containsUnsupportedAscii(text)) {
            throw IllegalArgumentException("블루투스 모드에서는 영문, 숫자, 기본 기호만 입력할 수 있습니다")
        }
        HidReports.asciiStrokes(text).forEach { stroke ->
            sendKeyboard(HidReports.keyboard(stroke.modifiers, intArrayOf(stroke.usage)))
            delay(18)
            sendKeyboard(HidReports.keyboardRelease())
            delay(12)
        }
    }

    override suspend fun launchApp(app: TvAppShortcut) {
        throw IllegalStateException("블루투스 모드에서는 앱 바로가기를 사용할 수 없습니다")
    }

    override suspend fun pointer(event: PointerEvent) {
        val buttons = if (event.click) 1 else event.buttons
        sendMouse(HidReports.mouse(buttons = buttons, dx = event.dx, dy = event.dy, wheel = event.wheel))
        if (event.click) {
            delay(30)
            sendMouse(HidReports.mouse())
        }
    }

    override fun isHealthy(): Boolean {
        return _snapshot.value.phase == ConnectionPhase.CONNECTED && host != null && hid != null
    }

    @SuppressLint("MissingPermission")
    override fun close() {
        if (hasConnectPermission()) {
            runCatching { hid?.unregisterApp() }
        }
        adapter()?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid)
        hid = null
        executor.shutdownNow()
    }

    @SuppressLint("MissingPermission")
    private fun register(proxy: BluetoothHidDevice) {
        if (registered) return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "myRemoteCon",
            "Android TV / webOS HID remote",
            "myRemoteCon",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptor.COMPOSITE,
        )
        val qos = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX,
        )
        val ok = proxy.registerApp(sdp, null, qos, executor, callback)
        if (!ok) {
            throw IllegalStateException("블루투스 HID 등록에 실패했습니다. 다른 HID 앱을 종료한 뒤 다시 시도해 주세요")
        }
    }

    private suspend fun tapKeyboard(usage: Int) {
        sendKeyboard(HidReports.keyboard(keys = intArrayOf(usage)))
        delay(30)
        sendKeyboard(HidReports.keyboardRelease())
    }

    private suspend fun tapConsumer(usage: Int) {
        sendConsumer(HidReports.consumer(usage))
        delay(30)
        sendConsumer(HidReports.consumerRelease())
    }

    @SuppressLint("MissingPermission")
    private fun sendKeyboard(report: ByteArray) {
        sendReport(HidDescriptor.REPORT_ID_KEYBOARD, report)
    }

    @SuppressLint("MissingPermission")
    private fun sendConsumer(report: ByteArray) {
        sendReport(HidDescriptor.REPORT_ID_CONSUMER, report)
    }

    @SuppressLint("MissingPermission")
    private fun sendMouse(report: ByteArray) {
        sendReport(HidDescriptor.REPORT_ID_MOUSE, report)
    }

    @SuppressLint("MissingPermission")
    private fun sendReport(id: Int, report: ByteArray) {
        val proxy = hid ?: throw IllegalStateException("블루투스 HID가 준비되지 않았습니다")
        val device = host ?: throw IllegalStateException("블루투스로 연결된 TV가 없습니다")
        if (!proxy.sendReport(device, id, report)) {
            throw IllegalStateException("블루투스 HID 리포트를 보내지 못했습니다")
        }
    }

    private fun adapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toRemote(): RemoteDevice {
        val label = if (hasConnectPermission()) name ?: address else address
        return RemoteDevice(
            id = "BLUETOOTH:$address",
            name = label,
            mode = TransportMode.BLUETOOTH,
            bluetoothAddress = address,
            paired = true,
        )
    }
}
