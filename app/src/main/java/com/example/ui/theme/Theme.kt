package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ReaDarkColorScheme = darkColorScheme(
  primary = ElectricCyan,
  onPrimary = DeepSlate,
  primaryContainer = CyanContainer,
  onPrimaryContainer = ElectricCyan,
  secondary = SoftViolet,
  onSecondary = DeepSlate,
  secondaryContainer = VioletContainer,
  onSecondaryContainer = SoftViolet,
  tertiary = EmeraldSignal,
  onTertiary = DeepSlate,
  tertiaryContainer = EmeraldContainer,
  onTertiaryContainer = EmeraldSignal,
  error = CoralError,
  onError = DeepSlate,
  errorContainer = CoralContainer,
  onErrorContainer = CoralError,
  background = DeepSlate,
  onBackground = TextPrimary,
  surface = MidnightSlate,
  onSurface = TextPrimary,
  surfaceVariant = RaisedSlate,
  onSurfaceVariant = TextSecondary,
  surfaceContainerLowest = ObsidianInk,
  surfaceContainerLow = DeepSlate,
  surfaceContainer = MidnightSlate,
  surfaceContainerHigh = RaisedSlate,
  surfaceContainerHighest = SlateHover,
  outline = SlateBorder,
  outlineVariant = SlateBorderBright,
)

val ReaShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun ReaStudioTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ReaDarkColorScheme,
    typography = ReaTypography,
    shapes = ReaShapes,
    content = content,
  )
}
