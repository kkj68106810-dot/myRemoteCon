package com.myremotecon

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import com.myremotecon.domain.TransportMode
import com.myremotecon.ui.RemoteApp
import com.myremotecon.ui.RemoteViewModel
import com.myremotecon.ui.theme.MyRemoteConTheme

class MainActivity : ComponentActivity() {
    private val viewModel: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyRemoteConTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                var permissionMessage by remember { mutableStateOf<String?>(null) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) { granted ->
                    if (granted.values.any { !it }) {
                        permissionMessage = "필요한 권한이 거부되었습니다. 블루투스 또는 주변 기기 검색이 제한될 수 있습니다."
                    }
                }
                val discoverableLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) { }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        val session = (application as MyRemoteConApplication).session
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> session.onAppForeground()
                            Lifecycle.Event.ON_STOP -> session.onAppBackground()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(state.connection.mode) {
                    val needed = requiredPermissions(state.connection.mode).filter {
                        ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
                }

                RemoteApp(
                    state = state,
                    permissionMessage = permissionMessage,
                    onDismissPermission = { permissionMessage = null },
                    onOpenPicker = viewModel::openPicker,
                    onSelectMode = viewModel::selectMode,
                    onDiscover = viewModel::discover,
                    onConnect = viewModel::connect,
                    onConnectManual = viewModel::connectManual,
                    onDisconnect = viewModel::disconnect,
                    onPairingCode = viewModel::setPairingCode,
                    onSubmitPairing = viewModel::submitPairingCode,
                    onCommand = viewModel::send,
                    onToggleTouchpad = viewModel::toggleTouchpad,
                    onPointer = viewModel::pointer,
                    onOpenKeyboard = viewModel::openKeyboard,
                    onOpenInputPicker = viewModel::openInputPicker,
                    onSwitchExternalInput = viewModel::switchExternalInput,
                    onSendText = viewModel::sendText,
                    onLaunchApp = viewModel::launchApp,
                    onSaveMac = viewModel::saveMac,
                    onWake = viewModel::wakeCurrent,
                    onClearBanner = viewModel::clearBanner,
                    onMakeDiscoverable = {
                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                        }
                        discoverableLauncher.launch(intent)
                    },
                )
            }
        }
    }

    private fun requiredPermissions(mode: TransportMode): List<String> {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        if (mode == TransportMode.BLUETOOTH) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                permissions += Manifest.permission.BLUETOOTH_CONNECT
                permissions += Manifest.permission.BLUETOOTH_SCAN
                permissions += Manifest.permission.BLUETOOTH_ADVERTISE
            } else {
                permissions += Manifest.permission.ACCESS_FINE_LOCATION
            }
        }
        return permissions
    }
}
