package idv.neo.mqtt.half.duplex.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
internal actual fun SystemAppearance(isDark: Boolean) {
}

@Composable
internal actual fun rememberSimpleNewsColorScheme(
    useDarkTheme: Boolean,
    useDynamicColor: Boolean
): ColorScheme {
    return if (useDarkTheme) DarkColorScheme else LightColorScheme
}