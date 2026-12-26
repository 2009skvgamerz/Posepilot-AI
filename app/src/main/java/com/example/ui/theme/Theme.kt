package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.AccentOption
import com.example.domain.model.ThemeOption

private val PosePilotShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun accentTriplet(accent: AccentOption): Triple<Color, Color, Color> = when (accent) {
    AccentOption.ELECTRIC_BLUE -> Triple(ElectricBlue, ElectricBlueSoft, ElectricBlueDark)
    AccentOption.STUDIO_VIOLET -> Triple(StudioViolet, StudioVioletSoft, StudioVioletDark)
    AccentOption.CYAN_ICE -> Triple(CyanIce, CyanIceSoft, CyanIceDark)
}

@Composable
fun PosePilotTheme(
    themeOption: ThemeOption = ThemeOption.DARK,
    accentOption: AccentOption = AccentOption.ELECTRIC_BLUE,
    content: @Composable () -> Unit
) {
    val useDark = when (themeOption) {
        ThemeOption.DARK -> true
        ThemeOption.LIGHT -> false
        ThemeOption.SYSTEM -> isSystemInDarkTheme()
    }
    val (primary, soft, containerDark) = accentTriplet(accentOption)

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.22f),
            onPrimaryContainer = soft,
            secondary = soft,
            onSecondary = StudioBlack,
            secondaryContainer = StudioSlateHigh,
            onSecondaryContainer = StudioTextPrimary,
            tertiary = AlignmentReady,
            background = StudioBlack,
            onBackground = StudioTextPrimary,
            surface = StudioCharcoal,
            onSurface = StudioTextPrimary,
            surfaceVariant = StudioSlate,
            onSurfaceVariant = StudioTextMuted,
            surfaceContainerLowest = StudioBlack,
            surfaceContainerLow = StudioCharcoal,
            surfaceContainer = StudioSlate,
            surfaceContainerHigh = StudioSlateHigh,
            outline = StudioHairline,
            outlineVariant = StudioHairline.copy(alpha = 0.65f),
            error = AlignmentWarning,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = containerDark,
            onPrimary = Color.White,
            primaryContainer = primary.copy(alpha = 0.14f),
            onPrimaryContainer = containerDark,
            secondary = primary,
            onSecondary = Color.White,
            secondaryContainer = PaperSurfaceAlt,
            onSecondaryContainer = PaperTextPrimary,
            tertiary = AlignmentReady,
            background = PaperBg,
            onBackground = PaperTextPrimary,
            surface = PaperSurface,
            onSurface = PaperTextPrimary,
            surfaceVariant = PaperSurfaceAlt,
            onSurfaceVariant = PaperTextMuted,
            surfaceContainerLowest = PaperSurface,
            surfaceContainerLow = PaperBg,
            surfaceContainer = PaperSurfaceAlt,
            surfaceContainerHigh = PaperHairline,
            outline = PaperHairline,
            outlineVariant = PaperHairline.copy(alpha = 0.7f),
            error = AlignmentWarning,
            onError = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PosePilotTypography,
        shapes = PosePilotShapes,
        content = content
    )
}
