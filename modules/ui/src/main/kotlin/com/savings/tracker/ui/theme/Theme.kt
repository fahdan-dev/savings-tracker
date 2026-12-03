package com.savings.tracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.savings.tracker.domain.model.ThemeMode

val SavingsTypography = Typography()

val SavingsShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val LightColors = lightColorScheme(
    primary = Emerald40,
    onPrimary = Color.White,
    primaryContainer = Emerald90,
    onPrimaryContainer = Emerald10,
    secondary = Sage40,
    onSecondary = Color.White,
    secondaryContainer = Sage90,
    onSecondaryContainer = Sage10,
    tertiary = Sand40,
    onTertiary = Color.White,
    tertiaryContainer = Sand90,
    onTertiaryContainer = Sand10,
    background = NeutralLightBackground,
    onBackground = Color(0xFF171D19),
    surface = NeutralLightBackground,
    onSurface = Color(0xFF171D19),
    surfaceVariant = NeutralLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF3F4943),
    outline = NeutralLightOutline,
    outlineVariant = Color(0xFFBFC9C1),
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val DarkColors = darkColorScheme(
    primary = Emerald80,
    onPrimary = Emerald20,
    primaryContainer = Emerald30,
    onPrimaryContainer = Emerald90,
    secondary = Sage80,
    onSecondary = Sage20,
    secondaryContainer = Color(0xFF354B40),
    onSecondaryContainer = Sage90,
    tertiary = Sand80,
    onTertiary = Sand20,
    tertiaryContainer = Color(0xFF3F4A42),
    onTertiaryContainer = Sand90,
    background = NeutralDarkBackground,
    onBackground = Color(0xFFDEE4DF),
    surface = NeutralDarkBackground,
    onSurface = Color(0xFFDEE4DF),
    surfaceVariant = NeutralDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFBFC9C1),
    outline = NeutralDarkOutline,
    outlineVariant = Color(0xFF3F4943),
    error = ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

@Composable
fun SavingsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SavingsTypography,
        shapes = SavingsShapes,
        content = content,
    )
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
