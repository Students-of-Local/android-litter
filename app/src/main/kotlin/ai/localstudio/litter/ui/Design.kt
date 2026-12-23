package ai.localstudio.litter.ui

import ai.localstudio.litter.Appearance
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LinkColor = Color(0xFF3F74F5)
val CodeTint = Color(0x24808080)

object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

object Size {
    val mark = 18.dp
    val touch = 48.dp
    val radius = 14.dp
    val swipe = 76.dp
    val thumbnail = 160.dp
    val list = 380.dp
    val reading = 760.dp
    val wide = 840.dp
}

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)

@Immutable
data class Tones(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val added: Color,
    val removed: Color,
    val addedSurface: Color,
    val removedSurface: Color,
)

private val LightTones = Tones(
    success = Color(0xFF047857),
    warning = Color(0xFFBB4D00),
    danger = Color(0xFFC10007),
    added = Color(0xFF1A803D),
    removed = Color(0xFFC22929),
    addedSurface = Color(0x1A2E9E52),
    removedSurface = Color(0x17DB3838),
)

private val DarkTones = Tones(
    success = Color(0xFF34D399),
    warning = Color(0xFFFFB900),
    danger = Color(0xFFFF6467),
    added = Color(0xFF57CC80),
    removed = Color(0xFFF56B6B),
    addedSurface = Color(0x1A2EB361),
    removedSurface = Color(0x1AEB4D4D),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B4ED8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E6F7),
    onPrimaryContainer = Color(0xFF1B4ED8),
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E9EB),
    onSecondaryContainer = Color(0xFF27272A),
    tertiary = Color(0xFF52525B),
    background = Color(0xFFFCFCFC),
    onBackground = Color(0xFF27272A),
    surface = Color(0xFFFCFCFC),
    onSurface = Color(0xFF27272A),
    surfaceVariant = Color(0xFFF4F4F5),
    onSurfaceVariant = Color(0xFF66666F),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF4F4F5),
    surfaceContainerHigh = Color(0xFFF4F4F5),
    surfaceContainerHighest = Color(0xFFE9E9EB),
    outline = Color(0xFFA1A1AA),
    outlineVariant = Color(0xFFE4E4E7),
    error = Color(0xFFC10007),
    onError = Color.White,
    errorContainer = Color(0xFFFCEBEC),
    onErrorContainer = Color(0xFFC10007),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5C8BFF),
    onPrimary = Color(0xFF05122E),
    primaryContainer = Color(0xFF121B34),
    onPrimaryContainer = Color(0xFF9DBBFF),
    secondary = Color(0xFFA3A3A3),
    onSecondary = Color(0xFF0A0A0A),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFF5F5F5),
    tertiary = Color(0xFFA3A3A3),
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFF5F5F5),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF9A9A9A),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF111111),
    surfaceContainer = Color(0xFF171717),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
    outline = Color(0xFF5A5A5A),
    outlineVariant = Color(0xFF242424),
    error = Color(0xFFFF6467),
    onError = Color(0xFF2B0506),
    errorContainer = Color(0xFF301214),
    onErrorContainer = Color(0xFFFF6467),
)

private val Type = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    )
}

private val LocalTones = staticCompositionLocalOf { LightTones }

val tones: Tones
    @Composable @ReadOnlyComposable get() = LocalTones.current

@Composable
fun isDark(appearance: Appearance) = when (appearance) {
    Appearance.System -> isSystemInDarkTheme()
    Appearance.Light -> false
    Appearance.Dark -> true
}

@Composable
fun LitterTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val dark = isDark(appearance)
    CompositionLocalProvider(LocalTones provides if (dark) DarkTones else LightTones) {
        MaterialTheme(if (dark) DarkColors else LightColors, typography = Type, content = content)
    }
}
