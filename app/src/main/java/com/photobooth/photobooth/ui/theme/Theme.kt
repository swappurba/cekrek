package com.photobooth.photobooth.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CekrekColorScheme = lightColorScheme(
    primary = CekrekCoral,
    onPrimary = Color.White,
    secondary = CekrekNavy,
    onSecondary = Color.White,
    tertiary = CekrekYellow,
    onTertiary = CekrekNavy,
    background = StudioPaperBg,
    onBackground = CekrekNavy,
    surface = StudioCardSurface,
    onSurface = CekrekNavy,
    surfaceVariant = StudioSoftSurface,
    onSurfaceVariant = MutedSlate,
    outline = StudioBorder,
    error = ErrorCoral,
    onError = Color.White
)

@Composable
fun PhotoboothTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CekrekColorScheme,
        typography = PhotoboothTypography,
        content = content
    )
}
