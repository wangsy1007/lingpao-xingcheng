package app.lingpao.xingcheng

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFFF3F6EC)
val Muted = Color(0xFFA7B3A0)
val Lime = Color(0xFFD6F25C)
val Bg = Color(0xFF10140F)
val Card = Color(0xFF1C2418)
val CardHigh = Color(0xFF263222)
val Amber = Color(0xFFE7B15A)
val Danger = Color(0xFFFF8C7A)

private val Colors = darkColorScheme(
    primary = Lime,
    onPrimary = Color(0xFF1A2208),
    secondary = Lime,
    background = Bg,
    surface = Card,
    surfaceVariant = CardHigh,
    onBackground = Ink,
    onSurface = Ink,
    onSurfaceVariant = Muted,
    error = Danger,
    outline = Color(0xFF3A4734),
)

@Composable
fun LingpaoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
