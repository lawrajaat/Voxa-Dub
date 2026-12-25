package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BlackWhiteColorScheme = darkColorScheme(
  primary = PureWhite,
  onPrimary = PureBlack,
  primaryContainer = SurfaceDark,
  onPrimaryContainer = PureWhite,
  secondary = TextSecondary,
  onSecondary = PureWhite,
  background = PureBlack,
  onBackground = PureWhite,
  surface = SurfaceDark,
  onSurface = PureWhite,
  surfaceVariant = TrackDark,
  onSurfaceVariant = TextSecondary,
  outline = BorderDark
)

@Composable
fun MyApplicationTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = BlackWhiteColorScheme,
    typography = Typography,
    content = content
  )
}
