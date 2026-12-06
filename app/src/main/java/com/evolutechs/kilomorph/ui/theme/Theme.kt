package com.evolutechs.kilomorph.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Orange = Color(0xFFFF6B2C)
private val Night = Color(0xFF14161F)

private val LightColors = lightColorScheme(primary = Orange, secondary = Night)
private val DarkColors = darkColorScheme(primary = Orange, background = Night, surface = Night)

@Composable
fun KilomorphTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
