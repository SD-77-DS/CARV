package com.carv.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.carv.app.data.ThemeMode

val Accent = Color(0xFF4FD1FF)
val Accent2 = Color(0xFF7C6CFF)
val Good = Color(0xFF3DDC97)
val Warn = Color(0xFFFFB84D)
val Bad = Color(0xFFFF6B6B)

private val Dark = darkColorScheme(
    primary = Accent, secondary = Accent2, background = Color(0xFF05060A), surface = Color(0xFF12141A),
    surfaceVariant = Color(0xFF1A1D26), onBackground = Color(0xFFF2F4F8), onSurface = Color(0xFFF2F4F8),
    onSurfaceVariant = Color(0xFF9AA1B2), outline = Color(0x22FFFFFF), onPrimary = Color(0xFF00232E),
)
private val Light = lightColorScheme(
    primary = Color(0xFF0A84C6), secondary = Color(0xFF5B4CE0), background = Color(0xFFF3F4F8), surface = Color.White,
    surfaceVariant = Color(0xFFE8EAF0), onBackground = Color(0xFF0B0D12), onSurface = Color(0xFF0B0D12),
    onSurfaceVariant = Color(0xFF596070), outline = Color(0x22000000), onPrimary = Color.White,
)

private val Type = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp, letterSpacing = 0.4.sp),
)

@Composable
fun CarvTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; ThemeMode.Light -> false }
    val target = if (dark) Dark else Light
    // Animated colour cross-fade for seamless dark/light transitions.
    val spec = tween<Color>(450)
    val scheme = target.copy(
        background = animateColorAsState(target.background, spec, label = "bg").value,
        surface = animateColorAsState(target.surface, spec, label = "surf").value,
        surfaceVariant = animateColorAsState(target.surfaceVariant, spec, label = "sv").value,
        onBackground = animateColorAsState(target.onBackground, spec, label = "ob").value,
        onSurface = animateColorAsState(target.onSurface, spec, label = "os").value,
    )
    MaterialTheme(colorScheme = scheme, typography = Type, content = content)
}
