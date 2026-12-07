package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val NexoraDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = Color(0xFF041521),
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = LightCyanInk,
    secondary = HyperMint,
    onSecondary = Color(0xFF041521),
    secondaryContainer = DeepMintContainer,
    onSecondaryContainer = LightMintInk,
    tertiary = ThermalAmber,
    onTertiary = Color(0xFF281800),
    error = PeakCoral,
    onError = Color(0xFF38000E),
    background = NexoraObsidian,
    onBackground = TextPrimaryDark,
    surface = NexoraSurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = NexoraCardDark,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = NexoraObsidian,
    surfaceContainerLow = NexoraSurfaceDark,
    surfaceContainer = NexoraCardDark,
    surfaceContainerHigh = NexoraCardElevatedDark,
    outline = NexoraOutlineDark,
    outlineVariant = NexoraOutlineSubtleDark
)

private val NexoraLightColorScheme = lightColorScheme(
    primary = CyanLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CyanLightContainer,
    onPrimaryContainer = Color(0xFF002933),
    secondary = MintLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = MintLightContainer,
    onSecondaryContainer = Color(0xFF002916),
    tertiary = Color(0xFFB86B00),
    onTertiary = Color.White,
    error = Color(0xFFD6284F),
    onError = Color.White,
    background = NexoraFrost,
    onBackground = TextPrimaryLight,
    surface = NexoraSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = NexoraCardLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = NexoraSurfaceLight,
    surfaceContainerHigh = NexoraCardLight,
    outline = NexoraOutlineLight,
    outlineVariant = Color(0xFFE0E7F2)
)

val NexoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    DARK, LIGHT, SYSTEM
}

@Composable
fun NexoraSpaceTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> NexoraDarkColorScheme
        else -> NexoraLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NexoraTypography,
        shapes = NexoraShapes,
        content = content
    )
}
