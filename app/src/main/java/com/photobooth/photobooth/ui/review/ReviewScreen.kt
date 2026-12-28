package com.photobooth.photobooth.ui.review

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.photobooth.photobooth.domain.model.LutFilter
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.StickerOption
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
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReviewScreen(
    mode: CaptureMode,
    photoPaths: List<String>,
    mirrorPreview: Boolean,
    selectedFilter: PhotoFilter,
    availableLuts: List<LutFilter> = emptyList(),
    selectedLutId: String? = null,
    lockedLutName: String? = null,
    lutIntensity: Float = 1f,
    brightnessOffset: Float = 0f,
    onSelectFilter: (PhotoFilter) -> Unit,
    onSelectLut: (String) -> Unit = {},
    onChangeLutIntensity: (Float) -> Unit = {},
    onChangeBrightness: (Float) -> Unit = {},
    renderLutPreview: suspend (String, String, Float, Float) -> Bitmap? = { _, _, _, _ -> null },
    availableStickers: List<StickerOption> = emptyList(),
    placedStickers: List<PlacedSticker>,
    onAddSticker: (StickerAsset) -> Unit,
    onAddStickerOption: (StickerOption) -> Unit = {},
    onMoveSticker: (String, Float, Float) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onClearStickers: () -> Unit,
    onRetakeAll: () -> Unit,
    onRetakeSingle: (Int) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeToolTab by remember { mutableIntStateOf(0) } // 0 = Filter, 1 = Sticker
    val composeColorFilter = remember(selectedFilter, selectedLutId, brightnessOffset) {
        if (selectedLutId != null) {
            null
        } else {
            val baseMatrix = selectedFilter.toColorMatrix()
            val needsBrightness = abs(brightnessOffset) > 0.5f
            if (baseMatrix == null && !needsBrightness) {
                null
            } else {
                val combined = android.graphics.ColorMatrix()
                if (baseMatrix != null) {
                    combined.postConcat(baseMatrix)
                }
                if (needsBrightness) {
                    combined.postConcat(
                        android.graphics.ColorMatrix(
                            floatArrayOf(
                                1f, 0f, 0f, 0f, brightnessOffset,
                                0f, 1f, 0f, 0f, brightnessOffset,
                                0f, 0f, 1f, 0f, brightnessOffset,
                                0f, 0f, 0f, 1f, 0f
                            )
                        )
                    )
                }
                ColorFilter.colorMatrix(ColorMatrix(combined.array))
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
    ) {
        val isSplitLandscape = maxWidth > maxHeight && maxWidth >= 620.dp
        val isTablet = maxWidth >= 600.dp

        if (isSplitLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.review_screen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = CekrekNavy,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ReviewPhotosArea(
                        mode = mode,
                        photoPaths = photoPaths,
                        mirrorPreview = mirrorPreview,
                        composeColorFilter = composeColorFilter,
                        selectedLutId = selectedLutId,
                        lutIntensity = lutIntensity,
                        brightnessOffset = brightnessOffset,
                        renderLutPreview = renderLutPreview,
                        placedStickers = placedStickers,
                        isTablet = isTablet,
                        onMoveSticker = onMoveSticker,
                        onRemoveSticker = onRemoveSticker,
                        onRetakeSingle = onRetakeSingle,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }

                Column(
                    modifier = Modifier
                        .widthIn(min = 310.dp, max = 440.dp)
                        .weight(0.95f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        ReviewToolDeck(
                            activeToolTab = activeToolTab,
                            onSelectTab = { activeToolTab = it },
                            lockedLutName = lockedLutName,
                            selectedFilter = selectedFilter,
                            availableLuts = availableLuts,
                            selectedLutId = selectedLutId,
                            lutIntensity = lutIntensity,
                            brightnessOffset = brightnessOffset,
                            availableStickers = availableStickers,
                            placedStickers = placedStickers,
                            onSelectFilter = onSelectFilter,
                            onSelectLut = onSelectLut,
                            onChangeLutIntensity = onChangeLutIntensity,
                            onChangeBrightness = onChangeBrightness,
                            onAddSticker = onAddSticker,
                            onAddStickerOption = onAddStickerOption,
                            onClearStickers = onClearStickers
                        )
                    }
                    ReviewActionBar(
                        canContinue = photoPaths.isNotEmpty(),
                        compact = true,
                        onRetakeAll = onRetakeAll,
                        onContinue = onContinue
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 960.dp)
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isTablet) 24.dp else 14.dp,
                            vertical = if (isTablet) 16.dp else 12.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.review_screen_title),
                        style = if (isTablet) {
                            MaterialTheme.typography.headlineLarge
                        } else {
                            MaterialTheme.typography.headlineMedium
                        },
                        color = CekrekNavy,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ReviewPhotosArea(
                        mode = mode,
                        photoPaths = photoPaths,
                        mirrorPreview = mirrorPreview,
                        composeColorFilter = composeColorFilter,
                        selectedLutId = selectedLutId,
                        lutIntensity = lutIntensity,
                        brightnessOffset = brightnessOffset,
                        renderLutPreview = renderLutPreview,
                        placedStickers = placedStickers,
                        isTablet = isTablet,
                        onMoveSticker = onMoveSticker,
                        onRemoveSticker = onRemoveSticker,
                        onRetakeSingle = onRetakeSingle,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ReviewToolDeck(
                        activeToolTab = activeToolTab,
                        onSelectTab = { activeToolTab = it },
                        lockedLutName = lockedLutName,
                        selectedFilter = selectedFilter,
                        availableLuts = availableLuts,
                        selectedLutId = selectedLutId,
                        lutIntensity = lutIntensity,
                        brightnessOffset = brightnessOffset,
                        availableStickers = availableStickers,
                        placedStickers = placedStickers,
                        onSelectFilter = onSelectFilter,
                        onSelectLut = onSelectLut,
                        onChangeLutIntensity = onChangeLutIntensity,
                        onChangeBrightness = onChangeBrightness,
                        onAddSticker = onAddSticker,
                        onAddStickerOption = onAddStickerOption,
                        onClearStickers = onClearStickers
                    )
                }

                Surface(
                    color = StudioCardSurface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        ReviewActionBar(
                            canContinue = photoPaths.isNotEmpty(),
                            compact = false,
                            onRetakeAll = onRetakeAll,
                            onContinue = onContinue,
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewPhotosArea(
    mode: CaptureMode,
    photoPaths: List<String>,
    mirrorPreview: Boolean,
    composeColorFilter: ColorFilter?,
    selectedLutId: String?,
    lutIntensity: Float,
    brightnessOffset: Float,
    renderLutPreview: suspend (String, String, Float, Float) -> Bitmap?,
    placedStickers: List<PlacedSticker>,
    isTablet: Boolean,
    onMoveSticker: (String, Float, Float) -> Unit,
    onRemoveSticker: (String) -> Unit,
    onRetakeSingle: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (mode == CaptureMode.SINGLE && photoPaths.isNotEmpty()) {
            Surface(
                color = StudioCardSurface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, StudioBorder),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxSize()
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    PhotoWithStickersPreview(
                        photoPath = photoPaths.first(),
                        contentDescription = stringResource(R.string.review_photo_label, 1),
                        mirrorPreview = mirrorPreview,
                        colorFilter = composeColorFilter,
                        selectedLutId = selectedLutId,
                        lutIntensity = lutIntensity,
                        brightnessOffset = brightnessOffset,
                        renderLutPreview = renderLutPreview,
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
                columns = GridCells.Adaptive(minSize = if (isTablet) 190.dp else 150.dp),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(photoPaths) { index, path ->
                    Surface(
                        color = StudioCardSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.05f)
                                    .clip(RoundedCornerShape(12.dp))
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
                                    selectedLutId = selectedLutId,
                                    lutIntensity = lutIntensity,
                                    brightnessOffset = brightnessOffset,
                                    renderLutPreview = renderLutPreview,
                                    placedStickers = placedStickers,
                                    interactiveStickers = index == 0,
                                    onMoveSticker = onMoveSticker,
                                    onRemoveSticker = onRemoveSticker,
                                    modifier = Modifier.fillMaxSize()
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .background(
                                            ViewfinderDarkBg.copy(alpha = 0.72f),
                                            RoundedCornerShape(50)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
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
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }

                            if (mode == CaptureMode.STRIP) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { onRetakeSingle(index) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = CekrekNavy,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.review_retake_single_button),
                                        style = MaterialTheme.typography.labelMedium.copy(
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
}

@Composable
private fun ReviewToolDeck(
    activeToolTab: Int,
    onSelectTab: (Int) -> Unit,
    lockedLutName: String?,
    selectedFilter: PhotoFilter,
    availableLuts: List<LutFilter>,
    selectedLutId: String?,
    lutIntensity: Float,
    brightnessOffset: Float,
    availableStickers: List<StickerOption>,
    placedStickers: List<PlacedSticker>,
    onSelectFilter: (PhotoFilter) -> Unit,
    onSelectLut: (String) -> Unit,
    onChangeLutIntensity: (Float) -> Unit,
    onChangeBrightness: (Float) -> Unit,
    onAddSticker: (StickerAsset) -> Unit,
    onAddStickerOption: (StickerOption) -> Unit,
    onClearStickers: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Clean Segmented Switch: Filter | Stiker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSoftSurface, RoundedCornerShape(14.dp))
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
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { onSelectTab(0) },
                    modifier = Modifier.weight(1f)
                )
                StudioToolTab(
                    selected = activeToolTab == 1,
                    label = stringResource(R.string.review_tab_sticker),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { onSelectTab(1) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (activeToolTab == 0) {
                if (lockedLutName != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CekrekCoral.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.review_lut_locked_badge, lockedLutName),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = CekrekCoral
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChipItem(
                            label = stringResource(filterLabelRes(PhotoFilter.NONE)),
                            swatchBrush = filterSwatchBrush(PhotoFilter.NONE),
                            selected = selectedFilter == PhotoFilter.NONE && selectedLutId == null,
                            onClick = { onSelectFilter(PhotoFilter.NONE) }
                        )
                        availableLuts.forEach { lut ->
                            FilterChipItem(
                                label = lut.name,
                                swatchBrush = lutSwatchBrush(lut),
                                selected = selectedLutId == lut.id,
                                onClick = { onSelectLut(lut.id) }
                            )
                        }
                        PhotoFilter.entries
                            .filter { it != PhotoFilter.NONE }
                            .forEach { filter ->
                                FilterChipItem(
                                    label = stringResource(filterLabelRes(filter)),
                                    swatchBrush = filterSwatchBrush(filter),
                                    selected = filter == selectedFilter && selectedLutId == null,
                                    onClick = { onSelectFilter(filter) }
                                )
                            }
                    }
                }

                // Compact LUT Intensity (when LUT active) + Quick Brightness sliders
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedLutId != null) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    R.string.review_lut_intensity_label,
                                    (lutIntensity * 100).roundToInt()
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = CekrekNavy
                            )
                            Slider(
                                value = lutIntensity,
                                onValueChange = onChangeLutIntensity,
                                valueRange = 0.2f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = CekrekCoral,
                                    activeTrackColor = CekrekCoral
                                ),
                                modifier = Modifier.heightIn(min = 36.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val brightInt = brightnessOffset.roundToInt()
                        val brightStr = if (brightInt > 0) "+$brightInt" else brightInt.toString()
                        Text(
                            text = stringResource(R.string.review_brightness_label, brightStr),
                            style = MaterialTheme.typography.labelMedium,
                            color = CekrekNavy
                        )
                        Slider(
                            value = brightnessOffset,
                            onValueChange = onChangeBrightness,
                            valueRange = -30f..45f,
                            colors = SliderDefaults.colors(
                                thumbColor = CekrekNavy,
                                activeTrackColor = CekrekNavy
                            ),
                            modifier = Modifier.heightIn(min = 36.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.review_sticker_drag_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (availableStickers.isNotEmpty()) {
                        availableStickers.forEach { option ->
                            OutlinedButton(
                                onClick = { onAddStickerOption(option) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 56.dp)
                            ) {
                                AsyncImage(
                                    model = option.coilModel,
                                    contentDescription = option.label,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = CekrekNavy,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    } else {
                        StickerAsset.entries.forEach { asset ->
                            OutlinedButton(
                                onClick = { onAddSticker(asset) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 56.dp)
                            ) {
                                AsyncImage(
                                    model = asset.coilModel,
                                    contentDescription = stringResource(stickerLabelRes(asset)),
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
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
                    }

                    if (placedStickers.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearStickers,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = ErrorCoral,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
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

@Composable
private fun ReviewActionBar(
    canContinue: Boolean,
    compact: Boolean,
    onRetakeAll: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val btnHeight = if (compact) 58.dp else 66.dp
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onRetakeAll,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, StudioBorder),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = btnHeight)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = CekrekNavy,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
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
            enabled = canContinue,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            modifier = Modifier
                .weight(1.1f)
                .defaultMinSize(minHeight = btnHeight)
        ) {
            Text(
                text = stringResource(R.string.review_continue_button),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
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
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CekrekNavy else StudioCardSurface.copy(alpha = 0.72f),
        contentColor = if (selected) Color.White else CekrekNavy,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.defaultMinSize(minHeight = 52.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            icon()
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    swatchBrush: Brush,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) CekrekCoral.copy(alpha = 0.08f) else StudioPaperBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CekrekCoral else StudioBorder
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(swatchBrush)
                    .border(1.dp, Color.White, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) CekrekCoral else CekrekNavy,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun lutSwatchBrush(lut: LutFilter): Brush {
    val colors = if (lut.swatchColorsArgb.size >= 2) {
        lut.swatchColorsArgb.map { Color(it) }
    } else {
        listOf(CekrekNavy, CekrekCoral)
    }
    return Brush.linearGradient(colors)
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
    selectedLutId: String?,
    lutIntensity: Float,
    brightnessOffset: Float,
    renderLutPreview: suspend (String, String, Float, Float) -> Bitmap?,
    placedStickers: List<PlacedSticker>,
    interactiveStickers: Boolean,
    onMoveSticker: (String, Float, Float) -> Unit,
    onRemoveSticker: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val lutPreviewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = photoPath,
        key2 = selectedLutId,
        key3 = "${(lutIntensity * 20).roundToInt()}_${brightnessOffset.roundToInt()}"
    ) {
        value = if (selectedLutId != null) {
            renderLutPreview(photoPath, selectedLutId, lutIntensity, brightnessOffset)?.asImageBitmap()
        } else {
            null
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val boxWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val currentLutPreview = lutPreviewBitmap
        if (currentLutPreview != null && selectedLutId != null) {
            Image(
                bitmap = currentLutPreview,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = if (mirrorPreview) -1f else 1f
                    }
            )
        } else {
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
        }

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
                    model = sticker.coilModel,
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
