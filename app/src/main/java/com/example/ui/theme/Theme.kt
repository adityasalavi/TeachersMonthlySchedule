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

private val LightColorScheme = lightColorScheme(
  primary = IndigoInk,
  onPrimary = Color.White,
  primaryContainer = IndigoSoftContainer,
  onPrimaryContainer = OnIndigoSoftContainer,
  secondary = SaffronAccent,
  onSecondary = Color.White,
  secondaryContainer = SaffronContainer,
  onSecondaryContainer = OnSaffronContainer,
  tertiary = EmeraldSuccess,
  onTertiary = Color.White,
  tertiaryContainer = EmeraldContainer,
  onTertiaryContainer = OnEmeraldContainer,
  background = PaperCream,
  onBackground = InkText,
  surface = WarmSurface,
  onSurface = InkText,
  surfaceVariant = SoftSlateSurface,
  onSurfaceVariant = MutedInkText,
  outline = WarmOutline,
  error = ErrorCrimson,
  errorContainer = ErrorContainerLight,
)

private val DarkColorScheme = darkColorScheme(
  primary = DarkPrimary,
  onPrimary = DarkOnPrimary,
  primaryContainer = IndigoInkLight,
  onPrimaryContainer = Color.White,
  secondary = DarkSecondary,
  onSecondary = DarkOnSecondary,
  secondaryContainer = OnSaffronContainer,
  onSecondaryContainer = SaffronContainer,
  tertiary = EmeraldContainer,
  onTertiary = OnEmeraldContainer,
  background = DarkBackground,
  onBackground = Color(0xFFF1F3FA),
  surface = DarkSurface,
  onSurface = Color(0xFFF1F3FA),
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = Color(0xFFB5BDD6),
  outline = DarkOutline,
)

val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MashikNiyojanTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = AppShapes,
    content = content,
  )
}
