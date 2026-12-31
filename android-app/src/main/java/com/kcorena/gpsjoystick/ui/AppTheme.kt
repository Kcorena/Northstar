package com.kcorena.gpsjoystick.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NorthstarColors = lightColorScheme(
    primary = Color(0xFF156F65),
    onPrimary = Color.White,
    secondary = Color(0xFF3F6B63),
    background = Color(0xFFF7FAF8),
    surface = Color(0xFFFEFFFE),
    onSurface = Color(0xFF16201E),
)

@Composable
fun NorthstarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NorthstarColors,
        content = content,
    )
}
