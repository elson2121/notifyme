package com.notifyme.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val EditorialLightColorScheme = lightColorScheme(
    primary = DeepBurgundy,
    onPrimary = WarmIvory,
    primaryContainer = SoftBlushBurgundy,
    onPrimaryContainer = DeepBurgundyInk,
    secondary = WarmUmber,
    onSecondary = WarmIvory,
    secondaryContainer = WarmSandTint,
    onSecondaryContainer = WarmUmberInk,
    tertiary = WarmOchre,
    onTertiary = WarmIvory,
    tertiaryContainer = WarmApricotCream,
    onTertiaryContainer = WarmOchreInk,
    error = EditorialCrimson,
    onError = WarmIvory,
    errorContainer = SoftCrimsonTint,
    onErrorContainer = EditorialCrimsonInk,
    background = WarmIvory,
    onBackground = WarmCharcoal,
    surface = WarmIvory,
    onSurface = WarmCharcoal,
    surfaceVariant = WarmLinen,
    onSurfaceVariant = MutedWarmTaupe,
    outline = WarmSand,
    outlineVariant = WarmSand,
    scrim = Color.Black,
    inverseSurface = WarmCharcoal,
    inverseOnSurface = WarmIvory,
    inversePrimary = MutedRose,
    surfaceDim = WarmIvoryDim,
    surfaceBright = SoftPaperWhite,
    surfaceContainerLowest = SoftPaperWhite,
    surfaceContainerLow = SoftPaperWhite,
    surfaceContainer = WarmCreamContainer,
    surfaceContainerHigh = SoftPaperWhite,
    surfaceContainerHighest = SoftPaperWhite,
)

private val EditorialDarkColorScheme = darkColorScheme(
    primary = MutedRose,
    onPrimary = DeepBurgundyInk,
    primaryContainer = DeepBurgundy,
    onPrimaryContainer = WarmIvory,
    secondary = WarmSand,
    onSecondary = WarmCharcoal,
    secondaryContainer = WarmUmberInk,
    onSecondaryContainer = WarmSandTint,
    tertiary = WarmApricotCream,
    onTertiary = WarmOchreInk,
    tertiaryContainer = WarmOchreInk,
    onTertiaryContainer = WarmApricotCream,
    error = SoftCrimsonTint,
    onError = EditorialCrimsonInk,
    errorContainer = EditorialCrimsonInk,
    onErrorContainer = SoftCrimsonTint,
    background = DarkEspressoBackground,
    onBackground = WarmIvory,
    surface = DarkEspressoSurface,
    onSurface = WarmIvory,
    surfaceVariant = DarkEspressoCard,
    onSurfaceVariant = DarkWarmTaupe,
    outline = DarkSandOutline,
    outlineVariant = DarkSandOutline,
    surfaceContainerLowest = DarkEspressoBackground,
    surfaceContainerLow = DarkEspressoSurface,
    surfaceContainer = DarkEspressoCard,
    surfaceContainerHigh = DarkEspressoCard,
    surfaceContainerHighest = DarkEspressoCard,
)

/**
 * Editorial Burgundy & Warm Cream theme for Notify Me.
 * Dynamic color is disabled by default so the brand palette is always applied consistently.
 */
@Composable
fun NotifyMeTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> EditorialDarkColorScheme
        else -> EditorialLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NotifyMeTypography,
        content = content,
    )
}
