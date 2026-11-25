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

private val CastlineLightColorScheme = lightColorScheme(
  primary = DeepLakeTeal,
  onPrimary = Color.White,
  primaryContainer = SeafoamMist,
  onPrimaryContainer = DeepLakeTealDark,
  secondary = CopperLure,
  onSecondary = Color.White,
  secondaryContainer = CopperLureSoft,
  onSecondaryContainer = Color(0xFF5C2604),
  tertiary = ReedsSage,
  onTertiary = Color.White,
  tertiaryContainer = ReedsSageSoft,
  onTertiaryContainer = Color(0xFF0E3329),
  background = DriftwoodSurface,
  onBackground = InkSlate,
  surface = DriftwoodCard,
  onSurface = InkSlate,
  surfaceVariant = DriftwoodVariant,
  onSurfaceVariant = MutedSlate,
  outline = OutlineMist,
  outlineVariant = Color(0xFFDDE6E9),
)

private val CastlineDarkColorScheme = darkColorScheme(
  primary = FjordTealPrimary,
  onPrimary = FjordOnPrimary,
  primaryContainer = DeepLakeTeal,
  onPrimaryContainer = SeafoamMist,
  secondary = CopperLureBright,
  onSecondary = Color(0xFF3D1700),
  secondaryContainer = Color(0xFF6B300C),
  onSecondaryContainer = CopperLureSoft,
  tertiary = Color(0xFF6CD3B5),
  onTertiary = Color(0xFF042E22),
  tertiaryContainer = ReedsSage,
  onTertiaryContainer = ReedsSageSoft,
  background = FjordBackground,
  onBackground = FjordText,
  surface = FjordSurface,
  onSurface = FjordText,
  surfaceVariant = FjordSurfaceHigh,
  onSurfaceVariant = FjordMuted,
  outline = FjordOutline,
  outlineVariant = Color(0xFF1F3842),
)

private val CastlineShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CastlineTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) CastlineDarkColorScheme else CastlineLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = CastlineTypography,
    shapes = CastlineShapes,
    content = content,
  )
}
