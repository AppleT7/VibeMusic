package com.vibemusic.app.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibemusic.app.data.prefs.AppFontStyle
import com.vibemusic.app.data.prefs.UserPreferencesState
import java.io.File

var SpotifyBlack by mutableStateOf(Color(0xFF121212))
    private set
var SpotifySurface by mutableStateOf(Color(0xFF181818))
    private set
var SpotifyElevated by mutableStateOf(Color(0xFF282828))
    private set
var SpotifyCard by mutableStateOf(Color(0xFF212121))
    private set
var SpotifyGreen by mutableStateOf(Color(0xFF1ED760))
    private set
var SpotifyTextPrimary by mutableStateOf(Color(0xFFFFFFFF))
    private set

val SpotifyTextSecondary = Color(0xFFB3B3B3)
val SpotifyError = Color(0xFFFF5252)
val VibeGlassBorder = Color.White.copy(alpha = 0.10f)
val VibeSubtleSurface = Color.White.copy(alpha = 0.06f)
val VibeTextMuted = Color(0xFF7D7D8A)

val LocalCornerRadius = staticCompositionLocalOf { 8.dp }
val LocalCardCornerRadius = staticCompositionLocalOf { 12.dp }
val LocalCompactMode = staticCompositionLocalOf { false }

@Composable
fun VibeMusicTheme(
    prefs: UserPreferencesState = UserPreferencesState(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val dynamicScheme = if (prefs.materialYouDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else null

    val accent = dynamicScheme?.primary ?: Color(prefs.accentColorHex)
    val bg = dynamicScheme?.background ?: Color(prefs.bgColorHex)
    val surface = dynamicScheme?.surface ?: Color(prefs.surfaceColorHex)
    val card = dynamicScheme?.surfaceVariant ?: Color(prefs.cardColorHex)
    val primaryText = Color(prefs.textColorHex)

    SpotifyGreen = accent
    SpotifyBlack = bg
    SpotifySurface = surface
    SpotifyCard = card
    SpotifyTextPrimary = primaryText
    SpotifyElevated = card.copy(
        red = (card.red + 0.06f).coerceAtMost(1f),
        green = (card.green + 0.06f).coerceAtMost(1f),
        blue = (card.blue + 0.06f).coerceAtMost(1f)
    )

    val customTypeface = remember(prefs.customFontPath) {
        prefs.customFontPath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) FontFamily(Typeface.createFromFile(f)) else null
            }.getOrNull()
        }
    }

    val fontFamily = when (prefs.fontStyle) {
        AppFontStyle.CUSTOM -> customTypeface ?: FontFamily.SansSerif
        AppFontStyle.SERIF, AppFontStyle.SERIF_BOLD -> FontFamily.Serif
        AppFontStyle.MONO, AppFontStyle.MONO_BOLD -> FontFamily.Monospace
        AppFontStyle.CURSIVE -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }

    val baseWeight = when (prefs.fontStyle) {
        AppFontStyle.SANS_BOLD, AppFontStyle.SERIF_BOLD, AppFontStyle.MONO_BOLD -> FontWeight.Bold
        AppFontStyle.SANS_LIGHT -> FontWeight.Light
        else -> FontWeight.Normal
    }

    val letterSpacing = when (prefs.fontStyle) {
        AppFontStyle.WIDE -> 0.8.sp
        AppFontStyle.COMPACT -> (-0.4).sp
        else -> (-0.25).sp
    }

    val scale = prefs.fontScale

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.Black,
        secondary = accent,
        onSecondary = Color.Black,
        background = bg,
        onBackground = primaryText,
        surface = surface,
        onSurface = primaryText,
        surfaceVariant = SpotifyElevated,
        onSurfaceVariant = SpotifyTextSecondary,
        error = SpotifyError,
        onError = Color.White
    )

    val typography = Typography(
        displaySmall = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (28 * scale).sp,
            lineHeight = (34 * scale).sp,
            letterSpacing = (-0.6).sp,
            color = primaryText
        ),
        headlineMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (24 * scale).sp,
            lineHeight = (30 * scale).sp,
            letterSpacing = (-0.4).sp,
            color = primaryText
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (20 * scale).sp,
            lineHeight = (26 * scale).sp,
            letterSpacing = letterSpacing,
            color = primaryText
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = if (baseWeight == FontWeight.Light) FontWeight.Normal else FontWeight.SemiBold,
            fontSize = (16 * scale).sp,
            lineHeight = (22 * scale).sp,
            letterSpacing = letterSpacing,
            color = primaryText
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = baseWeight,
            fontSize = (14 * scale).sp,
            lineHeight = (20 * scale).sp,
            letterSpacing = letterSpacing,
            color = SpotifyTextSecondary
        ),
        labelMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = baseWeight,
            fontSize = (12 * scale).sp,
            lineHeight = (16 * scale).sp,
            letterSpacing = letterSpacing,
            color = SpotifyTextSecondary
        )
    )

    CompositionLocalProvider(
        LocalCornerRadius provides Dp(prefs.cornerRadiusDp.toFloat()),
        LocalCardCornerRadius provides Dp(prefs.cardCornerRadiusDp.toFloat()),
        LocalCompactMode provides prefs.compactMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
