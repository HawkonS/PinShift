package tech.hawkon.pinshift.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import tech.hawkon.pinshift.core.model.ThemePreference

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F8DD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EBFA),
    onPrimaryContainer = Color(0xFF06314F),
    secondary = Color(0xFF506675),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E6F2),
    onSecondaryContainer = Color(0xFF132430),
    tertiary = Color(0xFFB84F3C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD2),
    onTertiaryContainer = Color(0xFF3D0903),
    background = Color(0xFFF4F8FC),
    onBackground = Color(0xFF1B2730),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B2730),
    error = Color(0xFFB84F3C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD2),
    onErrorContainer = Color(0xFF3D0903),
    surfaceVariant = Color(0xFFD9E6F0),
    onSurfaceVariant = Color(0xFF425460),
    surfaceContainer = Color(0xFFEBF3F9),
    surfaceContainerHigh = Color(0xFFE0ECF5),
    surfaceContainerLow = Color(0xFFF0F6FB),
    outline = Color(0xFF6C7F8C),
    outlineVariant = Color(0xFFC1D2DF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD0F7),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0A4E76),
    onPrimaryContainer = Color(0xFFC7E7FF),
    secondary = Color(0xFFB3CAD9),
    onSecondary = Color(0xFF1D3340),
    secondaryContainer = Color(0xFF344A58),
    onSecondaryContainer = Color(0xFFCFE4F1),
    tertiary = Color(0xFFFFB5A5),
    onTertiary = Color(0xFF5F160C),
    tertiaryContainer = Color(0xFF7D2E22),
    onTertiaryContainer = Color(0xFFFFDAD2),
    background = Color(0xFF0F1419),
    onBackground = Color(0xFFDDE7EF),
    surface = Color(0xFF0F1419),
    onSurface = Color(0xFFDDE7EF),
    error = Color(0xFFFFB5A5),
    onError = Color(0xFF5F160C),
    errorContainer = Color(0xFF7D2E22),
    onErrorContainer = Color(0xFFFFDAD2),
    surfaceVariant = Color(0xFF3B4A56),
    onSurfaceVariant = Color(0xFFBDCEDB),
    surfaceContainer = Color(0xFF18222A),
    surfaceContainerHigh = Color(0xFF222E38),
    surfaceContainerLow = Color(0xFF131C23),
    outline = Color(0xFF8698A5),
    outlineVariant = Color(0xFF3B4A56),
)

@Immutable
data class PinShiftPalette(
    val success: Color,
    val warning: Color,
    val coordinateSurfaceStart: Color,
    val coordinateSurfaceEnd: Color,
    val coordinateGrid: Color,
    val banner: Color,
)

private val LightPalette = PinShiftPalette(
    success = Color(0xFF1E7B5B),
    warning = Color(0xFF9A6100),
    coordinateSurfaceStart = Color(0xFFDCEFFA),
    coordinateSurfaceEnd = Color(0xFFF1F8FD),
    coordinateGrid = Color(0x141F8DD6),
    banner = Color(0xFFFFF2D8),
)

private val DarkPalette = PinShiftPalette(
    success = Color(0xFF7AD9C0),
    warning = Color(0xFFFFC46B),
    coordinateSurfaceStart = Color(0xFF103447),
    coordinateSurfaceEnd = Color(0xFF16222C),
    coordinateGrid = Color(0x268FD0F7),
    banner = Color(0xFF3A2F1A),
)

val LocalPinShiftColors = staticCompositionLocalOf { LightPalette }

@Composable
fun PinShiftTheme(
    preference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (preference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalPinShiftColors provides if (dark) DarkPalette else LightPalette) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content,
        )
    }
}
