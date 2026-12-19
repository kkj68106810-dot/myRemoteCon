package com.myremotecon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myremotecon.domain.ConnectionPhase
import com.myremotecon.domain.PairingKind
import com.myremotecon.domain.PointerEvent
import com.myremotecon.domain.RemoteCommand
import com.myremotecon.domain.RemoteDevice
import com.myremotecon.domain.TransportMode
import com.myremotecon.domain.TvAppShortcut
import com.myremotecon.domain.TvApps
import com.myremotecon.session.RemoteUiState
import com.myremotecon.ui.theme.RemoteAccent
import com.myremotecon.ui.theme.RemoteBackground
import com.myremotecon.ui.theme.RemoteMutedText
import com.myremotecon.ui.theme.RemoteOk
import com.myremotecon.ui.theme.RemotePower
import com.myremotecon.ui.theme.RemoteRaised
import com.myremotecon.ui.theme.RemoteSurface
import com.myremotecon.ui.theme.RemoteText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteApp(
    state: RemoteUiState,
    permissionMessage: String?,
    onDismissPermission: () -> Unit,
    onOpenPicker: (Boolean) -> Unit,
    onSelectMode: (TransportMode) -> Unit,
    onDiscover: () -> Unit,
    onConnect: (RemoteDevice) -> Unit,
    onConnectManual: (String, String?) -> Unit,
    onDisconnect: () -> Unit,
    onPairingCode: (String) -> Unit,
    onSubmitPairing: () -> Unit,
    onCommand: (RemoteCommand) -> Unit,
    onToggleTouchpad: () -> Unit,
    onPointer: (PointerEvent) -> Unit,
    onOpenKeyboard: (Boolean) -> Unit,
    onSendText: (String) -> Unit,
    onLaunchApp: (TvAppShortcut) -> Unit,
    onSaveMac: (String) -> Unit,
    onWake: () -> Unit,
    onClearBanner: () -> Unit,
    onMakeDiscoverable: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    fun press(command: RemoteCommand) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onCommand(command)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RemoteBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ConnectionBar(
                state = state,
                onOpenPicker = { onOpenPicker(true) },
            )
            Banner(
                text = state.error ?: state.info ?: permissionMessage,
                detail = state.connection.technicalDetail,
                onDismiss = {
                    onClearBanner()
                    onDismissPermission()
                },
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RoundKey(
                    label = "전원",
                    size = 68.dp,
                    color = RemotePower,
                    onClick = { press(RemoteCommand.POWER) },
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = "전원", tint = Color.White)
                }
                RoundKey(
                    label = "음소거",
                    size = 68.dp,
                    color = RemoteRaised,
                    onClick = { press(RemoteCommand.MUTE) },
                ) {
                    Icon(Icons.Filled.VolumeOff, contentDescription = "음소거", tint = RemoteText)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = !state.touchpadMode,
                    onClick = { if (state.touchpadMode) onToggleTouchpad() },
                    label = { Text("방향키") },
                )
                FilterChip(
                    selected = state.touchpadMode,
                    onClick = { if (!state.touchpadMode) onToggleTouchpad() },
                    label = { Text("터치패드") },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (state.touchpadMode) {
                Touchpad(onPointer = onPointer)
            } else {
                Dpad(onCommand = ::press)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                PillKey("뒤로") { press(RemoteCommand.BACK) }
                PillKey("홈") { press(RemoteCommand.HOME) }
                PillKey("메뉴") { press(RemoteCommand.MENU) }
                if (state.connection.mode == TransportMode.WEBOS) {
                    PillKey("종료") { press(RemoteCommand.EXIT) }
                }
            }
            Spacer(Modifier.height(18.dp))
            SectionLabel("볼륨 · 채널")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                PillKey("볼륨 −") { press(RemoteCommand.VOLUME_DOWN) }
                PillKey("볼륨 +") { press(RemoteCommand.VOLUME_UP) }
                PillKey("채널 −") { press(RemoteCommand.CHANNEL_DOWN) }
                PillKey("채널 +") { press(RemoteCommand.CHANNEL_UP) }
            }
            Spacer(Modifier.height(14.dp))
            SectionLabel("미디어")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                PillKey("되감기") { press(RemoteCommand.REWIND) }
                PillKey("재생/일시정지") { press(RemoteCommand.PLAY_PAUSE) }
                PillKey("빨리감기") { press(RemoteCommand.FAST_FORWARD) }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenKeyboard(true)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Keyboard, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("키보드 입력")
            }
            if (state.connection.mode != TransportMode.BLUETOOTH) {
                Spacer(Modifier.height(16.dp))
                SectionLabel("앱 바로가기")
                TvApps.shortcuts.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { app ->
                            Box(Modifier.weight(1f)) {
                                PillKey(app.label, fill = true) { onLaunchApp(app) }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        if (state.pickerOpen) {
            DevicePickerSheet(
                state = state,
                onDismiss = { onOpenPicker(false) },
                onSelectMode = onSelectMode,
                onDiscover = onDiscover,
                onConnect = onConnect,
                onConnectManual = onConnectManual,
                onDisconnect = onDisconnect,
                onSaveMac = onSaveMac,
                onWake = onWake,
                onMakeDiscoverable = onMakeDiscoverable,
            )
        }

        if (state.connection.pairingKind == PairingKind.ANDROID_TV_CODE &&
            state.connection.phase == ConnectionPhase.AWAITING_PAIRING
        ) {
            PairingCodeDialog(
                code = state.pairingCode,
                onCode = onPairingCode,
                onSubmit = onSubmitPairing,
                onDismiss = onDisconnect,
            )
        }

        if (state.connection.pairingKind == PairingKind.WEBOS_PROMPT &&
            state.connection.phase == ConnectionPhase.AWAITING_PAIRING
        ) {
            AlertDialog(
                onDismissRequest = onDisconnect,
                title = { Text("LG TV 연결 허용") },
                text = { Text("TV 화면에 연결 요청이 표시됩니다. 기존 리모컨으로 허용을 눌러 주세요.") },
                confirmButton = { TextButton(onClick = onDisconnect) { Text("취소") } },
            )
        }

        if (state.keyboardOpen) {
            KeyboardSheet(
                bluetooth = state.connection.mode == TransportMode.BLUETOOTH,
                onDismiss = { onOpenKeyboard(false) },
                onSend = onSendText,
            )
        }
    }
}

@Composable
private fun ConnectionBar(state: RemoteUiState, onOpenPicker: () -> Unit) {
    val connected = state.connection.phase == ConnectionPhase.CONNECTED
    val color = when (state.connection.phase) {
        ConnectionPhase.CONNECTED -> RemoteOk
        ConnectionPhase.CONNECTING, ConnectionPhase.RECONNECTING, ConnectionPhase.AWAITING_PAIRING -> RemoteAccent
        ConnectionPhase.ERROR -> RemotePower
        else -> RemoteMutedText
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(RemoteSurface)
            .clickable(onClick = onOpenPicker)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(RemoteRaised)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(state.connection.mode.badge, color = RemoteAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                state.connection.device?.name ?: "TV를 선택하세요",
                color = RemoteText,
                fontWeight = FontWeight.SemiBold,
            )
            Text(state.connection.message, color = RemoteMutedText, fontSize = 12.sp)
            if (!state.connection.stage.isNullOrBlank() && state.connection.phase != ConnectionPhase.CONNECTED) {
                Text(state.connection.stage, color = RemoteMutedText, fontSize = 11.sp)
            }
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(if (connected) "변경" else "연결", color = RemoteAccent, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Banner(text: String?, detail: String?, onDismiss: () -> Unit) {
    if (text.isNullOrBlank() && detail.isNullOrBlank()) return
    var expanded by remember { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RemoteRaised)
            .clickable(onClick = onDismiss)
            .padding(12.dp),
    ) {
        if (!text.isNullOrBlank()) {
            Text(text, color = RemoteText, fontSize = 13.sp)
        }
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                if (expanded) "기술 정보 숨기기" else "기술 정보 보기",
                color = RemoteAccent,
                fontSize = 12.sp,
                modifier = Modifier.clickable { expanded = !expanded },
            )
            if (expanded) {
                Text(detail, color = RemoteMutedText, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Dpad(onCommand: (RemoteCommand) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundKey("▲", 64.dp, RemoteRaised, { onCommand(RemoteCommand.DPAD_UP) }, showLabel = false) {
            Text("▲", color = RemoteText, fontSize = 20.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundKey("◀", 64.dp, RemoteRaised, { onCommand(RemoteCommand.DPAD_LEFT) }, showLabel = false) {
                Text("◀", color = RemoteText, fontSize = 20.sp)
            }
            Spacer(Modifier.width(12.dp))
            RoundKey("확인", 78.dp, RemoteAccent, { onCommand(RemoteCommand.DPAD_CENTER) }, showLabel = false) {
                Text("확인", color = Color(0xFF1A1408), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            RoundKey("▶", 64.dp, RemoteRaised, { onCommand(RemoteCommand.DPAD_RIGHT) }, showLabel = false) {
                Text("▶", color = RemoteText, fontSize = 20.sp)
            }
        }
        RoundKey("▼", 64.dp, RemoteRaised, { onCommand(RemoteCommand.DPAD_DOWN) }, showLabel = false) {
            Text("▼", color = RemoteText, fontSize = 20.sp)
        }
    }
}

@Composable
private fun Touchpad(onPointer: (PointerEvent) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.verticalGradient(listOf(RemoteRaised, RemoteSurface)),
            )
            .border(1.dp, Color(0xFF323846), RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPointer(PointerEvent(click = true))
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onPointer(PointerEvent(dx = drag.x.toInt(), dy = drag.y.toInt()))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = RemoteMutedText)
            Text("드래그로 이동, 탭으로 선택", color = RemoteMutedText, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RoundKey(
    label: String,
    size: Dp,
    color: Color,
    onClick: () -> Unit,
    showLabel: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { content() }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(label, color = RemoteMutedText, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PillKey(label: String, fill: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(RemoteRaised)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = RemoteText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = RemoteMutedText,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicePickerSheet(
    state: RemoteUiState,
    onDismiss: () -> Unit,
    onSelectMode: (TransportMode) -> Unit,
    onDiscover: () -> Unit,
    onConnect: (RemoteDevice) -> Unit,
    onConnectManual: (String, String?) -> Unit,
    onDisconnect: () -> Unit,
    onSaveMac: (String) -> Unit,
    onWake: () -> Unit,
    onMakeDiscoverable: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var host by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf(state.connection.device?.macAddress.orEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = RemoteSurface) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("연결 방식", color = RemoteText, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransportMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.connection.mode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.badge) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onDiscover, modifier = Modifier.fillMaxWidth()) {
                Text(if (state.discovering) "검색 중…" else "주변 기기 검색")
            }
            if (state.connection.mode == TransportMode.BLUETOOTH) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = onMakeDiscoverable, modifier = Modifier.fillMaxWidth()) {
                    Text("이 휴대전화를 검색 가능하게 만들기")
                }
                Text(
                    "TV의 블루투스 설정에서 이 휴대전화를 선택한 뒤, 아래 목록에서 연결하세요.",
                    color = RemoteMutedText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("IP 주소 직접 입력") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onConnectManual(host, mac.ifBlank { null }) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("이 IP로 연결") }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = mac,
                onValueChange = { mac = it },
                label = { Text("MAC 주소 (Wake-on-LAN, 선택)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onSaveMac(mac) }) { Text("MAC 저장") }
                TextButton(onClick = onWake) { Text("전원 켜기") }
                TextButton(onClick = onDisconnect) { Text("연결 해제") }
            }
            DeviceList("검색된 기기", state.discovered, onConnect)
            DeviceList("최근 연결", state.recent.filter { it.mode == state.connection.mode }, onConnect)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DeviceList(title: String, devices: List<RemoteDevice>, onConnect: (RemoteDevice) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Text(title, color = RemoteMutedText, fontSize = 12.sp)
    if (devices.isEmpty()) {
        Text("표시할 기기가 없습니다", color = RemoteMutedText, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
    }
    devices.forEach { device ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(RemoteRaised)
                .clickable { onConnect(device) }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(device.name, color = RemoteText, fontWeight = FontWeight.Medium)
                Text(
                    device.host ?: device.bluetoothAddress ?: device.id,
                    color = RemoteMutedText,
                    fontSize = 12.sp,
                )
            }
            Text("연결", color = RemoteAccent)
        }
    }
}

@Composable
private fun PairingCodeDialog(
    code: String,
    onCode: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Android TV 페어링") },
        text = {
            Column {
                Text("TV 화면에 표시된 6자리 16진수 코드를 입력하세요.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = onCode,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                    ),
                    label = { Text("예: A1B2C3") },
                )
            }
        },
        confirmButton = { TextButton(onClick = onSubmit, enabled = code.length == 6) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyboardSheet(
    bluetooth: Boolean,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = RemoteSurface) {
        Column(Modifier.padding(18.dp)) {
            Text("텍스트 보내기", color = RemoteText, fontWeight = FontWeight.Bold)
            if (bluetooth) {
                Text(
                    "블루투스 모드는 영문·숫자·기본 기호만 전송됩니다. 한글은 Wi-Fi 모드를 사용하세요.",
                    color = RemoteMutedText,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("TV로 보낼 내용") },
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onSend(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("전송") }
            Spacer(Modifier.height(16.dp))
        }
    }
}
