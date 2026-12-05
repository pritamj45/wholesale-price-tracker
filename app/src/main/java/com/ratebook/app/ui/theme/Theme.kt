package com.ratebook.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RateBookColorScheme = lightColorScheme(
    primary = Color(0xFF0F5C4D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0F0E6),
    onPrimaryContainer = Color(0xFF052B22),
    secondary = Color(0xFF3E6373),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E9F2),
    onSecondaryContainer = Color(0xFF102A35),
    background = Color(0xFFF7F9F8),
    onBackground = Color(0xFF161D1B),
    surface = Color.White,
    onSurface = Color(0xFF161D1B),
    surfaceVariant = Color(0xFFE7ECEA),
    onSurfaceVariant = Color(0xFF424D49),
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun RateBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RateBookColorScheme,
        content = content
    )
}
