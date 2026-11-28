package com.bookify.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.bookify.app.data.settings.AppThemeMode

private val DarkColorScheme =
  darkColorScheme(
    primary = CafeDarkPrimary,
    onPrimary = CafeDarkOnPrimary,
    primaryContainer = CafeDarkPrimaryContainer,
    onPrimaryContainer = CafeDarkOnPrimaryContainer,
    secondary = CafeDarkSecondary,
    onSecondary = CafeDarkOnSecondary,
    secondaryContainer = CafeDarkSecondaryContainer,
    onSecondaryContainer = CafeDarkOnSecondaryContainer,
    tertiary = CafeDarkTertiary,
    onTertiary = CafeDarkOnTertiary,
    tertiaryContainer = CafeDarkTertiaryContainer,
    onTertiaryContainer = CafeDarkOnTertiaryContainer,
    error = CafeDarkError,
    onError = CafeDarkOnError,
    errorContainer = CafeDarkErrorContainer,
    onErrorContainer = CafeDarkOnErrorContainer,
    background = CafeDarkSurface,
    onBackground = CafeDarkOnSurface,
    surface = CafeDarkSurface,
    onSurface = CafeDarkOnSurface,
    surfaceVariant = CafeDarkSurfaceContainerHighest,
    onSurfaceVariant = CafeDarkOnSurfaceVariant,
    surfaceContainerLowest = CafeDarkSurfaceContainerLowest,
    surfaceContainerLow = CafeDarkSurfaceContainerLow,
    surfaceContainer = CafeDarkSurfaceContainer,
    surfaceContainerHigh = CafeDarkSurfaceContainerHigh,
    surfaceContainerHighest = CafeDarkSurfaceContainerHighest,
    surfaceDim = CafeDarkSurfaceDim,
    surfaceBright = CafeDarkSurfaceBright,
    inverseSurface = CafeDarkInverseSurface,
    inverseOnSurface = CafeDarkInverseOnSurface,
    inversePrimary = CafeDarkInversePrimary,
    outline = CafeDarkOutline,
    outlineVariant = CafeDarkOutlineVariant,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = CafeLightPrimary,
    onPrimary = CafeLightOnPrimary,
    primaryContainer = CafeLightPrimaryContainer,
    onPrimaryContainer = CafeLightOnPrimaryContainer,
    secondary = CafeLightSecondary,
    onSecondary = CafeLightOnSecondary,
    secondaryContainer = CafeLightSecondaryContainer,
    onSecondaryContainer = CafeLightOnSecondaryContainer,
    tertiary = CafeLightTertiary,
    onTertiary = CafeLightOnTertiary,
    tertiaryContainer = CafeLightTertiaryContainer,
    onTertiaryContainer = CafeLightOnTertiaryContainer,
    error = CafeLightError,
    onError = CafeLightOnError,
    errorContainer = CafeLightErrorContainer,
    onErrorContainer = CafeLightOnErrorContainer,
    background = CafeLightSurface,
    onBackground = CafeLightOnSurface,
    surface = CafeLightSurface,
    onSurface = CafeLightOnSurface,
    surfaceVariant = CafeLightSurfaceContainerHighest,
    onSurfaceVariant = CafeLightOnSurfaceVariant,
    surfaceContainerLowest = CafeLightSurfaceContainerLowest,
    surfaceContainerLow = CafeLightSurfaceContainerLow,
    surfaceContainer = CafeLightSurfaceContainer,
    surfaceContainerHigh = CafeLightSurfaceContainerHigh,
    surfaceContainerHighest = CafeLightSurfaceContainerHighest,
    surfaceDim = CafeLightSurfaceDim,
    surfaceBright = CafeLightSurfaceBright,
    inverseSurface = CafeLightInverseSurface,
    inverseOnSurface = CafeLightInverseOnSurface,
    inversePrimary = CafeLightInversePrimary,
    outline = CafeLightOutline,
    outlineVariant = CafeLightOutlineVariant,
  )

val BookIfyShapes =
  Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp),
  )

@Composable
fun isDarkThemeResolved(themeMode: AppThemeMode): Boolean =
  when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

@Composable
fun BookIfyTheme(
  themeMode: AppThemeMode = AppThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val useDark = isDarkThemeResolved(themeMode)
  MaterialTheme(
    colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
    typography = BookIfyTypography,
    shapes = BookIfyShapes,
    content = content,
  )
}
