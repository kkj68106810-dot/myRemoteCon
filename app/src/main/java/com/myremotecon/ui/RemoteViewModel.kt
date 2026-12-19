package com.myremotecon.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.myremotecon.MyRemoteConApplication
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.session.RemoteUiState
import com.myremotecon.transport.bluetooth.BluetoothHidTransport
import kotlinx.coroutines.flow.StateFlow

class RemoteViewModel(application: Application) : AndroidViewModel(application) {
    private val session = (application as MyRemoteConApplication).session
    private val controller = session.controller
    val bluetooth: BluetoothHidTransport = session.bluetooth

    val state: StateFlow<RemoteUiState> = controller.state

    fun openPicker(open: Boolean) = controller.openPicker(open)
    fun openKeyboard(open: Boolean) = controller.openKeyboard(open)
    fun openInputPicker(open: Boolean) = controller.openInputPicker(open)
    fun switchExternalInput(inputId: String) = controller.switchExternalInput(inputId)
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
}
