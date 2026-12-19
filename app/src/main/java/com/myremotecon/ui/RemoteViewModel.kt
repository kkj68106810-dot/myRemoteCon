package com.myremotecon.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myremotecon.data.PrefsDeviceStore
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.session.RemoteSessionController
import com.myremotecon.session.RemoteUiState
import com.myremotecon.transport.androidtv.AndroidTvDiscovery
import com.myremotecon.transport.androidtv.AndroidTvTransport
import com.myremotecon.transport.androidtv.ClientCertificateStore
import com.myremotecon.transport.bluetooth.BluetoothDiscovery
import com.myremotecon.transport.bluetooth.BluetoothHidTransport
import com.myremotecon.transport.webos.WebOsDiscovery
import com.myremotecon.transport.webos.WebOsTransport
import kotlinx.coroutines.flow.StateFlow

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PrefsDeviceStore(application)
    private val certificates = ClientCertificateStore(
        java.io.File(application.filesDir, "androidtv-client.p12"),
        store.clientCertificateAlias(),
    )
    private val androidTv = AndroidTvTransport(certificates, viewModelScope)
    private val webOs = WebOsTransport(store, viewModelScope)
    val bluetooth = BluetoothHidTransport(application, viewModelScope)

    private val controller = RemoteSessionController(
        transports = mapOf(
            TransportMode.ANDROID_TV to androidTv,
            TransportMode.WEBOS to webOs,
            TransportMode.BLUETOOTH to bluetooth,
        ),
        discoveries = mapOf(
            TransportMode.ANDROID_TV to AndroidTvDiscovery(application),
            TransportMode.WEBOS to WebOsDiscovery(application),
            TransportMode.BLUETOOTH to BluetoothDiscovery(bluetooth),
        ),
        store = store,
        scope = viewModelScope,
    )

    val state: StateFlow<RemoteUiState> = controller.state

    fun openPicker(open: Boolean) = controller.openPicker(open)
    fun openKeyboard(open: Boolean) = controller.openKeyboard(open)
    fun toggleTouchpad() = controller.toggleTouchpad()
    fun setPairingCode(code: String) = controller.setPairingCode(code)
    fun clearBanner() = controller.clearBanner()
    fun selectMode(mode: TransportMode) = controller.selectMode(mode)
    fun discover() = controller.discover()
    fun connect(device: RemoteDevice) = controller.connect(device)
    fun connectManual(host: String, mac: String?) =
        controller.connectManual(controller.state.value.connection.mode, host, mac = mac)
    fun disconnect() = controller.disconnect()
    fun submitPairingCode() = controller.submitPairingCode()
    fun send(command: RemoteCommand) = controller.send(command)
    fun sendText(text: String) = controller.sendText(text)
    fun launchApp(app: TvAppShortcut) = controller.launchApp(app)
    fun pointer(event: PointerEvent) = controller.pointer(event)
    fun wakeCurrent() = controller.wakeCurrent()
    fun saveMac(mac: String) = controller.saveMac(mac)

    override fun onCleared() {
        controller.close()
        androidTv.close()
        webOs.close()
        bluetooth.close()
        super.onCleared()
    }
}
