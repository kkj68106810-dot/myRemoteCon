package com.myremotecon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RemoteBackground = Color(0xFF0C0E12)
val RemoteSurface = Color(0xFF171B22)
val RemoteRaised = Color(0xFF232833)
val RemoteAccent = Color(0xFFE8B15A)
val RemotePower = Color(0xFFE25B4A)
val RemoteMute = Color(0xFF7C8BA1)
val RemoteOk = Color(0xFF3DDC97)
val RemoteText = Color(0xFFF3F0E8)
val RemoteMutedText = Color(0xFF9AA3B2)

private val DarkColors = darkColorScheme(
    primary = RemoteAccent,
    onPrimary = Color(0xFF1A1408),
    background = RemoteBackground,
    onBackground = RemoteText,
    surface = RemoteSurface,
    onSurface = RemoteText,
    secondary = RemoteOk,
    error = RemotePower,
)

@Composable
fun MyRemoteConTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content,
    )
}
