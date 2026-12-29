package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePosture

@Immutable
data class KelvinExtraColors(
    val hairline: Color,
    val warning: Color,
    val warningContainer: Color,
    val sage: Color,
    val sageContainer: Color,
    val onSageContainer: Color,
    val surfaceSoft: Color,
    val elevatedCard: Color
)

val LocalKelvinColors = staticCompositionLocalOf {
    KelvinExtraColors(
        hairline = HairlineLight,
        warning = AmberOchre,
        warningContainer = AmberContainer,
        sage = MutedSage,
        sageContainer = SageContainer,
        onSageContainer = SageOnContainer,
        surfaceSoft = LinenSurface,
        elevatedCard = SoftCreamElevated
    )
}

private val KelvinLightColors = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = TerracottaOnContainer,
    secondary = MutedSage,
    onSecondary = Color.White,
    secondaryContainer = SageContainer,
    onSecondaryContainer = SageOnContainer,
    tertiary = AmberOchre,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = CharcoalInk,
    background = AlabasterBg,
    onBackground = CharcoalInk,
    surface = AlabasterBg,
    onSurface = CharcoalInk,
    surfaceVariant = LinenSurface,
    onSurfaceVariant = WarmTaupe,
    surfaceContainerLowest = SoftCreamElevated,
    surfaceContainerLow = LinenSurface,
    surfaceContainer = WarmSandContainer,
    surfaceContainerHigh = WarmSandContainer,
    outline = HairlineLight,
    outlineVariant = HairlineLight,
    error = SoftCrimson,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = SoftCrimson
)

private val KelvinDarkColors = darkColorScheme(
    primary = SoftTerracotta,
    onPrimary = Color(0xFF2E140B),
    primaryContainer = SoftTerracottaContainer,
    onPrimaryContainer = SoftTerracottaOnContainer,
    secondary = SoftSage,
    onSecondary = Color(0xFF132219),
    secondaryContainer = SoftSageContainer,
    onSecondaryContainer = SoftSageOnContainer,
    tertiary = SoftAmber,
    onTertiary = Color(0xFF291A06),
    tertiaryContainer = SoftAmberContainer,
    onTertiaryContainer = CreamParchment,
    background = EspressoBg,
    onBackground = CreamParchment,
    surface = EspressoBg,
    onSurface = CreamParchment,
    surfaceVariant = WalnutSurface,
    onSurfaceVariant = WarmStone,
    surfaceContainerLowest = SoftCharcoalElevated,
    surfaceContainerLow = WalnutSurface,
    surfaceContainer = DeepClayContainer,
    surfaceContainerHigh = DeepClayContainer,
    outline = HairlineDark,
    outlineVariant = HairlineDark,
    error = SoftRose,
    onError = Color(0xFF31100E),
    errorContainer = SoftRoseContainer,
    onErrorContainer = SoftRose
)

val KelvinShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KelvinTheme(
    themePosture: ThemePosture = ThemePosture.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePosture) {
        ThemePosture.SYSTEM -> isSystemInDarkTheme()
        ThemePosture.LIGHT -> false
        ThemePosture.DARK -> true
    }
    val extraColors = if (darkTheme) {
        KelvinExtraColors(
            hairline = HairlineDark,
            warning = SoftAmber,
            warningContainer = SoftAmberContainer,
            sage = SoftSage,
            sageContainer = SoftSageContainer,
            onSageContainer = SoftSageOnContainer,
            surfaceSoft = WalnutSurface,
            elevatedCard = SoftCharcoalElevated
        )
    } else {
        KelvinExtraColors(
            hairline = HairlineLight,
            warning = AmberOchre,
            warningContainer = AmberContainer,
            sage = MutedSage,
            sageContainer = SageContainer,
            onSageContainer = SageOnContainer,
            surfaceSoft = LinenSurface,
            elevatedCard = SoftCreamElevated
        )
    }
    CompositionLocalProvider(LocalKelvinColors provides extraColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) KelvinDarkColors else KelvinLightColors,
            typography = KelvinTypography,
            shapes = KelvinShapes,
            content = content
        )
    }
}
