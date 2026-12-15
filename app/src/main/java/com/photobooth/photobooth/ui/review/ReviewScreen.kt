package com.photobooth.photobooth.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.photobooth.photobooth.R
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import com.photobooth.photobooth.ui.theme.ViewfinderDarkBg
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ReviewScreen(
    mode: CaptureMode,
    photoPaths: List<String>,
    mirrorPreview: Boolean,
    selectedFilter: PhotoFilter,
    placedStickers: List<PlacedSticker>,
    onSelectFilter: (PhotoFilter) -> Unit,
    onAddSticker: (StickerAsset) -> Unit,
    onMoveSticker: (String, Float, Float) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onClearStickers: () -> Unit,
    onRetakeAll: () -> Unit,
    onRetakeSingle: (Int) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeToolTab by remember { mutableIntStateOf(0) } // 0 = Filter, 1 = Sticker
    val composeColorFilter = remember(selectedFilter) {
        selectedFilter.toColorMatrix()?.let { matrix ->
            ColorFilter.colorMatrix(ColorMatrix(matrix.array))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.review_screen_title),
                style = MaterialTheme.typography.headlineLarge,
                color = CekrekNavy,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (mode == CaptureMode.SINGLE && photoPaths.isNotEmpty()) {
                    Surface(
                        color = StudioCardSurface,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(modifier = Modifier.padding(10.dp)) {
                            PhotoWithStickersPreview(
                                photoPath = photoPaths.first(),
                                contentDescription = stringResource(R.string.review_photo_label, 1),
                                mirrorPreview = mirrorPreview,
                                colorFilter = composeColorFilter,
                                placedStickers = placedStickers,
                                interactiveStickers = true,
                                onMoveSticker = onMoveSticker,
                                onRemoveSticker = onRemoveSticker,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(StudioSoftSurface)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 190.dp),
                        contentPadding = PaddingValues(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(photoPaths) { index, path ->
                            Surface(
                                color = StudioCardSurface,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(StudioSoftSurface)
                                    ) {
                                        PhotoWithStickersPreview(
                                            photoPath = path,
                                            contentDescription = stringResource(
                                                if (mode == CaptureMode.GIF) {
                                                    R.string.review_gif_frame_label
                                                } else {
                                                    R.string.review_photo_label
                                                },
                                                index + 1
                                            ),
                                            mirrorPreview = mirrorPreview,
                                            colorFilter = composeColorFilter,
                                            placedStickers = placedStickers,
                                            interactiveStickers = index == 0,
                                            onMoveSticker = onMoveSticker,
                                            onRemoveSticker = onRemoveSticker,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .background(
                                                    ViewfinderDarkBg.copy(alpha = 0.72f),
                                                    RoundedCornerShape(50)
                                                )
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (mode == CaptureMode.GIF) {
                                                        R.string.review_gif_frame_label
                                                    } else {
                                                        R.string.review_photo_label
                                                    },
                                                    index + 1
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    if (mode == CaptureMode.STRIP) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { onRetakeSingle(index) },
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, StudioBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 72.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = CekrekNavy,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.review_retake_single_button),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = CekrekNavy,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filter & Sticker studio deck
            Surface(
                color = StudioCardSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Segmented switch: Filter | Stiker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioSoftSurface, RoundedCornerShape(16.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioToolTab(
                            selected = activeToolTab == 0,
                            label = stringResource(R.string.review_tab_filter),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = { activeToolTab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        StudioToolTab(
                            selected = activeToolTab == 1,
                            label = stringResource(R.string.review_tab_sticker),
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEmotions,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            onClick = { activeToolTab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeToolTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PhotoFilter.entries.forEach { filter ->
                                val isSelected = filter == selectedFilter
                                Surface(
                                    color = if (isSelected) CekrekCoral.copy(alpha = 0.08f) else StudioPaperBg,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) CekrekCoral else StudioBorder
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 72.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onSelectFilter(filter) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(filterSwatchBrush(filter))
                                                .border(1.dp, Color.White, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(filterLabelRes(filter)),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) CekrekCoral else CekrekNavy,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.review_sticker_drag_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSlate
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StickerAsset.entries.forEach { asset ->
                                OutlinedButton(
                                    onClick = { onAddSticker(asset) },
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                                ) {
                                    AsyncImage(
                                        model = asset.coilModel,
                                        contentDescription = stringResource(stickerLabelRes(asset)),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(stickerLabelRes(asset)),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = CekrekNavy,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            if (placedStickers.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onClearStickers,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.45f)),
                                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = null,
                                        tint = ErrorCoral
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.review_sticker_clear),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = ErrorCoral,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Docked white bottom action bar
        Surface(
            color = StudioCardSurface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onRetakeAll,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.5.dp, StudioBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = CekrekNavy,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.review_retake_all_button),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = CekrekNavy,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onContinue,
                    enabled = photoPaths.isNotEmpty(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.1f)
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.review_continue_button),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        softWrap = false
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

@Composable
private fun StudioToolTab(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (selected) 2.dp else 0.dp,
            pressedElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) CekrekNavy else Color.Transparent,
            contentColor = if (selected) Color.White else MutedSlate
        ),
        modifier = modifier.defaultMinSize(minHeight = 72.dp)
    ) {
        icon()
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun filterSwatchBrush(filter: PhotoFilter): Brush = when (filter) {
    PhotoFilter.NONE -> Brush.linearGradient(
        listOf(Color(0xFF4F8DF7), Color(0xFFF45B3E), Color(0xFFF7C443))
    )
    PhotoFilter.GRAYSCALE -> Brush.linearGradient(
        listOf(Color(0xFF1F232E), Color(0xFF8C92A3), Color(0xFFE6E8EE))
    )
    PhotoFilter.WARM -> Brush.linearGradient(
        listOf(Color(0xFFE8683C), Color(0xFFF7B94B))
    )
    PhotoFilter.COOL -> Brush.linearGradient(
        listOf(Color(0xFF3A7BD5), Color(0xFF70D6FF))
    )
    PhotoFilter.VINTAGE -> Brush.linearGradient(
        listOf(Color(0xFF8D6E52), Color(0xFFDCC39A))
    )
}

@Composable
private fun PhotoWithStickersPreview(
    photoPath: String,
    contentDescription: String,
    mirrorPreview: Boolean,
    colorFilter: ColorFilter?,
    placedStickers: List<PlacedSticker>,
    interactiveStickers: Boolean,
    onMoveSticker: (String, Float, Float) -> Unit,
    onRemoveSticker: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val boxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        AsyncImage(
            model = File(photoPath),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = if (mirrorPreview) -1f else 1f
                }
        )

        placedStickers.forEach { sticker ->
            val stickerSizePx = (boxWidthPx.coerceAtMost(boxHeightPx)) * sticker.normalizedSize
            val stickerSizeDp = with(density) { stickerSizePx.toDp() }
            val centerXPx = sticker.normalizedX * boxWidthPx
            val centerYPx = sticker.normalizedY * boxHeightPx

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (centerXPx - stickerSizePx / 2f).roundToInt(),
                            (centerYPx - stickerSizePx / 2f).roundToInt()
                        )
                    }
                    .size(stickerSizeDp)
                    .then(
                        if (interactiveStickers) {
                            Modifier
                                .border(
                                    width = 1.5.dp,
                                    color = CekrekCoral.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .pointerInput(sticker.id, boxWidthPx, boxHeightPx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x / boxWidthPx
                                        val dy = dragAmount.y / boxHeightPx
                                        onMoveSticker(sticker.id, dx, dy)
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
            ) {
                AsyncImage(
                    model = sticker.asset.coilModel,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )

                if (interactiveStickers) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(28.dp)
                            .background(ErrorCoral, CircleShape)
                            .clickable { onRemoveSticker(sticker.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun filterLabelRes(filter: PhotoFilter): Int = when (filter) {
    PhotoFilter.NONE -> R.string.review_filter_none
    PhotoFilter.GRAYSCALE -> R.string.review_filter_grayscale
    PhotoFilter.WARM -> R.string.review_filter_warm
    PhotoFilter.COOL -> R.string.review_filter_cool
    PhotoFilter.VINTAGE -> R.string.review_filter_vintage
}

private fun stickerLabelRes(asset: StickerAsset): Int = when (asset) {
    StickerAsset.CROWN -> R.string.review_sticker_crown
    StickerAsset.GLASSES -> R.string.review_sticker_glasses
    StickerAsset.HEART -> R.string.review_sticker_heart
    StickerAsset.STAR -> R.string.review_sticker_star
    StickerAsset.PARTY_HAT -> R.string.review_sticker_party_hat
}
