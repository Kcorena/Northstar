package com.kcorena.gpsjoystick.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NorthstarColors = lightColorScheme(
    primary = Color(0xFF066553),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCEEFE0),
    surfaceVariant = Color(0xFFE4EFE9),
    surfaceContainerHigh = Color(0xFFF7FCF9),
    onSurfaceVariant = Color(0xFF49665D),
    outline = Color(0xFF76988B),
    outlineVariant = Color(0xFFCBDED5),
    secondary = Color(0xFF3F6B63),
    background = Color(0xFFF3F8F5),
    surface = Color(0xFFFEFFFE),
    onSurface = Color(0xFF13372F),
)

// Balance short Chinese paragraphs at large font scales without shrinking the user's text.
private val NorthstarType = Typography().run {
    copy(
        bodyLarge = bodyLarge.copy(lineBreak = LineBreak.Heading),
        bodyMedium = bodyMedium.copy(lineBreak = LineBreak.Heading),
        bodySmall = bodySmall.copy(lineBreak = LineBreak.Heading),
        labelLarge = labelLarge.copy(lineBreak = LineBreak.Heading),
    )
}

@Composable
fun NorthstarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NorthstarColors,
        typography = NorthstarType,
        content = content,
    )
}
