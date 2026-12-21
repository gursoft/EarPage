package com.gursoft.earpage.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.data.ReaderTheme

@Immutable
data class AppColors(
    val paper: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val chip: Color,
    val read: Color,        // okuma vurgusu (petrol)
    val readSoft: Color,
    val listen: Color,      // dinleme vurgusu (kehribar)
    val listenSoft: Color,
    val listenInk: Color,
    val danger: Color,
    val onAccent: Color,
    val isDark: Boolean,
)

// Renkler logodan: mor zemin, lavanta fil, krem sayfalar, turuncu ayraç
val LightColors = AppColors(
    paper = Color(0xFFF8F4FC), surface = Color(0xFFFFFFFF), ink = Color(0xFF1F1535),
    muted = Color(0xFF5F5577), line = Color(0xFFE5DCF2), chip = Color(0xFFEFE8F8),
    read = Color(0xFF6A2FC0), readSoft = Color(0xFFEDE4FA),
    listen = Color(0xFFB35A00), listenSoft = Color(0xFFFFE9D1), listenInk = Color(0xFF7A3B00),
    danger = Color(0xFFB3261E), onAccent = Color(0xFFFFFFFF), isDark = false,
)

val DarkColors = AppColors(
    paper = Color(0xFF150D29), surface = Color(0xFF21173C), ink = Color(0xFFF4EEFF),
    muted = Color(0xFFB9ADD3), line = Color(0xFF3A2C5C), chip = Color(0xFF2C2050),
    read = Color(0xFFB794F6), readSoft = Color(0xFF33245A),
    listen = Color(0xFFF5A33A), listenSoft = Color(0xFF45290F), listenInk = Color(0xFFFFC98A),
    danger = Color(0xFFF2B8B5), onAccent = Color(0xFF1A0F33), isDark = true,
)

/** Oynatıcı ekranı her zaman koyu mor (logonun zemini). */
object PlayerColors {
    val bg = Color(0xFF1A1033)
    val card = Color(0xFF2A1D4B)
    val text = Color(0xFFF7F1FF)
    val muted = Color(0xFFC3B6DE)
    val faint = Color(0xFF8E80AE)
    val line = Color(0xFF4A3B6E)
    val accent = Color(0xFFF5A33A)        // turuncu ayraç
    val onAccent = Color(0xFF1A1033)
    val accentBright = Color(0xFFF5A33A)
    val highlight = Color(0x55F5A33A)
}

data class ReaderPalette(val bg: Color, val text: Color, val muted: Color, val bar: Color)

fun readerPalette(theme: ReaderTheme): ReaderPalette = when (theme) {
    ReaderTheme.Light -> ReaderPalette(Color(0xFFFFFFFF), Color(0xFF1E1C19), Color(0xFF5E584F), Color(0xFFFFFFFF))
    ReaderTheme.Sepia -> ReaderPalette(Color(0xFFF3E7D0), Color(0xFF3B2F22), Color(0xFF6B5B45), Color(0xFFF8EEDC))
    ReaderTheme.Gray -> ReaderPalette(Color(0xFF5B5A57), Color(0xFFF2F0EA), Color(0xFFD9D6CE), Color(0xFF4E4D4A))
    ReaderTheme.Dark -> ReaderPalette(Color(0xFF130D20), Color(0xFFE9E3F4), Color(0xFFA99FC0), Color(0xFF1D1530))
}

val LocalAppColors = staticCompositionLocalOf { LightColors }

val C: AppColors
    @Composable get() = LocalAppColors.current

val Serif = FontFamily.Serif
val Sans = FontFamily.SansSerif

object Type {
    val display = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp)
    val title = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp)
    val bookTitle = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp)
    val body = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp)
    val bodyStrong = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp)
    val overline = TextStyle(fontFamily = Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
    val button = TextStyle(fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun EarPageTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(
        primary = colors.read, onPrimary = colors.onAccent, secondary = colors.listen, onSecondary = colors.onAccent,
        background = colors.paper, onBackground = colors.ink, surface = colors.surface, onSurface = colors.ink,
        surfaceVariant = colors.chip, onSurfaceVariant = colors.muted, outline = colors.line, error = colors.danger,
        surfaceContainerHigh = colors.surface, surfaceContainerLow = colors.surface, surfaceContainer = colors.surface,
    ) else lightColorScheme(
        primary = colors.read, onPrimary = colors.onAccent, secondary = colors.listen, onSecondary = colors.onAccent,
        background = colors.paper, onBackground = colors.ink, surface = colors.surface, onSurface = colors.ink,
        surfaceVariant = colors.chip, onSurfaceVariant = colors.muted, outline = colors.line, error = colors.danger,
        surfaceContainerHigh = colors.surface, surfaceContainerLow = colors.surface, surfaceContainer = colors.surface,
    )
    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Kitap kapakları için renk çiftleri (zemin, yazı). */
val CoverStyles = listOf(
    Color(0xFF5B239F) to Color(0xFFFCEBD6),
    Color(0xFF2A1458) to Color(0xFFF7F1FF),
    Color(0xFFC9B8F0) to Color(0xFF1F1535),
    Color(0xFFF5A33A) to Color(0xFF1F1535),
    Color(0xFF3B2A7A) to Color(0xFFFCEBD6),
    Color(0xFFFCE9D2) to Color(0xFF3A1F6E),
)
