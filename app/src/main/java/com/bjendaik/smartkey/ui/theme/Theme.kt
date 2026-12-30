package com.bjendaik.smartkey.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.bjendaik.smartkey.data.ThemePreference

val EmeraldAccent = Color(0xFF16A34A)
val EmeraldBright = Color(0xFF22C55E)
val CyanAccent = Color(0xFF0284C7)
val CyanBright = Color(0xFF38BDF8)
val AmberAccent = Color(0xFFD97706)
val AmberBright = Color(0xFFF59E0B)
val RoseAccent = Color(0xFFE11D48)
val RoseBright = Color(0xFFF43F5E)

private val DarkPalette = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = Color(0xFF042211),
    secondary = CyanBright,
    onSecondary = Color(0xFF05202E),
    tertiary = AmberBright,
    background = Color(0xFF090F17),
    onBackground = Color(0xFFEBF2FA),
    surface = Color(0xFF121B27),
    onSurface = Color(0xFFEBF2FA),
    surfaceVariant = Color(0xFF1A2636),
    onSurfaceVariant = Color(0xFF96A9BF),
    error = RoseBright,
    outline = Color(0xFF263549)
)

private val LightPalette = lightColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color.White,
    secondary = CyanAccent,
    onSecondary = Color.White,
    tertiary = AmberAccent,
    background = Color(0xFFF4F7FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EEF5),
    onSurfaceVariant = Color(0xFF475569),
    error = RoseAccent,
    outline = Color(0xFFCBD5E1)
)

@Composable
fun MySmartkeyTheme(
    preference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (preference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkPalette else LightPalette,
        content = content
    )
}
