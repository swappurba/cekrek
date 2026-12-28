package com.photobooth.photobooth.ui.mode

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.photobooth.photobooth.R
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.CekrekYellow
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg

@Composable
fun ModeScreen(
    onSelectMode: (CaptureMode) -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
    ) {
        val isTablet = maxWidth >= 600.dp
        val isShortLandscape = maxWidth > maxHeight && maxHeight < 520.dp
        val horizontalPad = if (isTablet) 32.dp else 18.dp
        val verticalPad = if (isShortLandscape) 14.dp else 24.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPad, vertical = verticalPad),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.mode_screen_title),
                style = if (isShortLandscape) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.headlineLarge
                },
                color = CekrekNavy,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(if (isShortLandscape) 12.dp else 20.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 1040.dp)
                    .fillMaxWidth()
            ) {
                val isLandscape = maxWidth > maxHeight
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTablet) 20.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeOptionVerticalCard(
                            title = stringResource(R.string.mode_single_title),
                            description = stringResource(R.string.mode_single_desc),
                            icon = Icons.Rounded.PhotoCamera,
                            tint = CekrekCoral,
                            compact = isShortLandscape,
                            onClick = { onSelectMode(CaptureMode.SINGLE) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = if (isShortLandscape) 140.dp else 230.dp)
                        )
                        ModeOptionVerticalCard(
                            title = stringResource(R.string.mode_strip_title),
                            description = stringResource(R.string.mode_strip_desc),
                            icon = Icons.Rounded.ViewAgenda,
                            tint = CekrekNavy,
                            compact = isShortLandscape,
                            onClick = { onSelectMode(CaptureMode.STRIP) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = if (isShortLandscape) 140.dp else 230.dp)
                        )
                        ModeOptionVerticalCard(
                            title = stringResource(R.string.mode_gif_title),
                            description = stringResource(R.string.mode_gif_desc),
                            icon = Icons.Rounded.GifBox,
                            tint = CekrekYellow,
                            compact = isShortLandscape,
                            onClick = { onSelectMode(CaptureMode.GIF) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = if (isShortLandscape) 140.dp else 230.dp)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ModeOptionHorizontalCard(
                            title = stringResource(R.string.mode_single_title),
                            description = stringResource(R.string.mode_single_desc),
                            icon = Icons.Rounded.PhotoCamera,
                            tint = CekrekCoral,
                            compact = !isTablet,
                            onClick = { onSelectMode(CaptureMode.SINGLE) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 580.dp)
                                .defaultMinSize(minHeight = if (isTablet) 140.dp else 112.dp)
                        )
                        ModeOptionHorizontalCard(
                            title = stringResource(R.string.mode_strip_title),
                            description = stringResource(R.string.mode_strip_desc),
                            icon = Icons.Rounded.ViewAgenda,
                            tint = CekrekNavy,
                            compact = !isTablet,
                            onClick = { onSelectMode(CaptureMode.STRIP) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 580.dp)
                                .defaultMinSize(minHeight = if (isTablet) 140.dp else 112.dp)
                        )
                        ModeOptionHorizontalCard(
                            title = stringResource(R.string.mode_gif_title),
                            description = stringResource(R.string.mode_gif_desc),
                            icon = Icons.Rounded.GifBox,
                            tint = CekrekYellow,
                            compact = !isTablet,
                            onClick = { onSelectMode(CaptureMode.GIF) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 580.dp)
                                .defaultMinSize(minHeight = if (isTablet) 140.dp else 112.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isShortLandscape) 12.dp else 20.dp))

            OutlinedButton(
                onClick = onBackHome,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, StudioBorder),
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 340.dp)
                    .defaultMinSize(minHeight = if (isShortLandscape) 56.dp else 68.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = CekrekNavy,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.mode_back_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = CekrekNavy
                )
            }
        }
    }
}

@Composable
private fun ModeOptionHorizontalCard(
    title: String,
    description: String,
    icon: ImageVector,
    tint: Color,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 16.dp else 22.dp,
                    vertical = if (compact) 16.dp else 20.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 60.dp else 72.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (tint == CekrekYellow) CekrekNavy else tint,
                    modifier = Modifier.size(if (compact) 30.dp else 36.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (compact) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    color = CekrekNavy
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MutedSlate,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun ModeOptionVerticalCard(
    title: String,
    description: String,
    icon: ImageVector,
    tint: Color,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 14.dp else 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 56.dp else 76.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (tint == CekrekYellow) CekrekNavy else tint,
                    modifier = Modifier.size(if (compact) 30.dp else 40.dp)
                )
            }
            Spacer(modifier = Modifier.height(if (compact) 10.dp else 16.dp))
            Text(
                text = title,
                style = if (compact) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                color = CekrekNavy,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )
        }
    }
}
