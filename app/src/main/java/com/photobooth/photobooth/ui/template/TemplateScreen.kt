package com.photobooth.photobooth.ui.template

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.photobooth.photobooth.R
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface

@Composable
fun TemplateScreen(
    viewModel: TemplateViewModel,
    onContinue: (Template) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
    ) {
        val isTablet = maxWidth >= 600.dp
        val isShortLandscape = maxWidth > maxHeight && maxHeight < 520.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.template_screen_title),
                style = if (isShortLandscape) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.headlineLarge
                },
                color = CekrekNavy,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = if (isShortLandscape) 14.dp else 22.dp,
                        bottom = if (isShortLandscape) 8.dp else 14.dp,
                        start = 20.dp,
                        end = 20.dp
                    )
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 1120.dp)
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 28.dp else 14.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uiState.isLoading -> {
                        CircularProgressIndicator(
                            color = CekrekCoral,
                            strokeWidth = 5.dp,
                            modifier = Modifier.size(64.dp)
                        )
                    }

                    uiState.templates.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.template_empty),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MutedSlate,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(
                                minSize = if (isTablet) 190.dp else 152.dp
                            ),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = uiState.templates,
                                key = { it.id }
                            ) { template ->
                                TemplateCard(
                                    template = template,
                                    selected = template.id == uiState.selectedTemplateId,
                                    onClick = { viewModel.selectTemplate(template.id) }
                                )
                            }
                        }
                    }
                }
            }

            // Clean docked bottom action bar centered nicely on tablets
            Surface(
                color = StudioCardSurface,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxWidth()
                            .padding(
                                horizontal = 20.dp,
                                vertical = if (isShortLandscape) 10.dp else 14.dp
                            ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.5.dp, StudioBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = if (isShortLandscape) 56.dp else 68.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = CekrekNavy,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.template_back_button),
                                style = MaterialTheme.typography.labelLarge,
                                color = CekrekNavy
                            )
                        }

                        Button(
                            onClick = {
                                uiState.selectedTemplate?.let(onContinue)
                            },
                            enabled = uiState.selectedTemplate != null,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CekrekCoral,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = if (isShortLandscape) 56.dp else 68.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.template_next_button),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: Template,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 4.dp else 1.dp),
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) CekrekCoral else StudioBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioSoftSurface),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = template.overlayCoilModel(),
                    contentDescription = template.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                )

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(32.dp)
                            .background(CekrekCoral, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = template.name,
                color = CekrekNavy,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            val orientationLabel = stringResource(
                if (template.orientation == TemplateOrientation.PORTRAIT) {
                    R.string.template_orientation_portrait
                } else {
                    R.string.template_orientation_landscape
                }
            )
            val slotLabel = stringResource(R.string.template_slot_count, template.slots.size)

            Text(
                text = "$slotLabel • $orientationLabel",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) CekrekCoral else MutedSlate,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
