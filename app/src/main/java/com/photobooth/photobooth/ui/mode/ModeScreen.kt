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
import androidx.compose.foundation.shape.RoundedCornerShape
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.mode_screen_title),
            style = MaterialTheme.typography.headlineLarge,
            color = CekrekNavy,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isLandscape = maxWidth > maxHeight
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModeOptionVerticalCard(
                        title = stringResource(R.string.mode_single_title),
                        description = stringResource(R.string.mode_single_desc),
                        icon = Icons.Rounded.PhotoCamera,
                        tint = CekrekCoral,
                        onClick = { onSelectMode(CaptureMode.SINGLE) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 240.dp)
                    )
                    ModeOptionVerticalCard(
                        title = stringResource(R.string.mode_strip_title),
                        description = stringResource(R.string.mode_strip_desc),
                        icon = Icons.Rounded.ViewAgenda,
                        tint = CekrekNavy,
                        onClick = { onSelectMode(CaptureMode.STRIP) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 240.dp)
                    )
                    ModeOptionVerticalCard(
                        title = stringResource(R.string.mode_gif_title),
                        description = stringResource(R.string.mode_gif_desc),
                        icon = Icons.Rounded.GifBox,
                        tint = CekrekYellow,
                        onClick = { onSelectMode(CaptureMode.GIF) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 240.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ModeOptionHorizontalCard(
                        title = stringResource(R.string.mode_single_title),
                        description = stringResource(R.string.mode_single_desc),
                        icon = Icons.Rounded.PhotoCamera,
                        tint = CekrekCoral,
                        onClick = { onSelectMode(CaptureMode.SINGLE) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                    ModeOptionHorizontalCard(
                        title = stringResource(R.string.mode_strip_title),
                        description = stringResource(R.string.mode_strip_desc),
                        icon = Icons.Rounded.ViewAgenda,
                        tint = CekrekNavy,
                        onClick = { onSelectMode(CaptureMode.STRIP) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                    ModeOptionHorizontalCard(
                        title = stringResource(R.string.mode_gif_title),
                        description = stringResource(R.string.mode_gif_desc),
                        icon = Icons.Rounded.GifBox,
                        tint = CekrekYellow,
                        onClick = { onSelectMode(CaptureMode.GIF) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedButton(
            onClick = onBackHome,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, StudioBorder),
            modifier = Modifier
                .widthIn(min = 240.dp, max = 360.dp)
                .defaultMinSize(minHeight = 74.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = CekrekNavy,
                modifier = Modifier.size(24.dp)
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

@Composable
private fun ModeOptionHorizontalCard(
    title: String,
    description: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (tint == CekrekYellow) CekrekNavy else tint,
                    modifier = Modifier.size(36.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MutedSlate,
                modifier = Modifier.size(30.dp)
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (tint == CekrekYellow) CekrekNavy else tint,
                    modifier = Modifier.size(42.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = CekrekNavy,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )
        }
    }
}
