package com.myremotecon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RemoteBackground = Color(0xFF090A0D)
val RemoteBackgroundEnd = Color(0xFF12151C)
val RemoteSurface = Color(0xFF141820)
val RemoteRaised = Color(0xFF1C212B)
val RemoteRaisedHi = Color(0xFF262C38)
val RemoteAccent = Color(0xFFC9B48A)
val RemotePower = Color(0xFFC45C52)
val RemoteInput = Color(0xFF7E8FBF)
val RemoteMute = Color(0xFF8B93A3)
val RemoteOk = Color(0xFF3DDC97)
val RemoteText = Color(0xFFF4F1EA)
val RemoteMutedText = Color(0xFF8E97A6)
val RemoteHairline = Color(0x1AFFFFFF)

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
