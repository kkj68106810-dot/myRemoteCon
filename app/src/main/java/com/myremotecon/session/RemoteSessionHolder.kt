package com.myremotecon.session

import android.app.Application
import com.myremotecon.data.PrefsDeviceStore
import com.myremotecon.domain.TransportMode
import com.myremotecon.service.RemoteConnectionService
import com.myremotecon.transport.androidtv.AndroidTvDiscovery
import com.myremotecon.transport.androidtv.AndroidTvTransport
import com.myremotecon.transport.androidtv.ClientCertificateStore
import com.myremotecon.transport.bluetooth.BluetoothDiscovery
import com.myremotecon.transport.bluetooth.BluetoothHidTransport
import com.myremotecon.transport.webos.WebOsDiscovery
import com.myremotecon.transport.webos.WebOsTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class RemoteSessionHolder(private val app: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = PrefsDeviceStore(app)
    private val certificates = ClientCertificateStore(
        File(app.filesDir, "androidtv-client.p12"),
        store.clientCertificateAlias(),
    )
    private val androidTv = AndroidTvTransport(certificates, scope)
    private val webOs = WebOsTransport(store, scope)
    val bluetooth = BluetoothHidTransport(app, scope)

    val controller = RemoteSessionController(
        transports = mapOf(
            TransportMode.ANDROID_TV to androidTv,
            TransportMode.WEBOS to webOs,
            TransportMode.BLUETOOTH to bluetooth,
        ),
        discoveries = mapOf(
            TransportMode.ANDROID_TV to AndroidTvDiscovery(app),
            TransportMode.WEBOS to WebOsDiscovery(app),
            TransportMode.BLUETOOTH to BluetoothDiscovery(bluetooth),
        ),
        store = store,
        scope = scope,
    )

    val state: StateFlow<RemoteUiState> = controller.state

    init {
        scope.launch {
            controller.state.collect { ui ->
                RemoteConnectionService.sync(app, ui.connection)
            }
        }
    }

    fun onAppBackground() = controller.onAppBackground()

    fun onAppForeground() = controller.onAppForeground()

    fun disconnectFromNotification() = controller.disconnect()
}
