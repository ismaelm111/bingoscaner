package com.example.bingo.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = DeepPurple,
    secondary = DarkIndigo,
    tertiary = GoldenYellow,
    background = DarkBg,
    surface = CardBg,
    onPrimary = TextLight,
    onSecondary = TextLight,
    onTertiary = Color.Black,
    onBackground = TextLight,
    onSurface = TextLight,
    error = ErrorRed
)

private val LightColorScheme = DarkColorScheme // Enforce dark theme style everywhere for a consistent gaming visual vibe

@Composable
fun BingoTheme(
  darkTheme: Boolean = true, // Force dark theme by default
  dynamicColor: Boolean = false, // Disable dynamic colors to keep design integrity
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
