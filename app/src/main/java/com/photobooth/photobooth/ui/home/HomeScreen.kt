package com.photobooth.photobooth.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.photobooth.photobooth.R
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.CekrekYellow
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun HomeScreen(
    homeBannerPath: String = "",
    showStorageBlockedDialog: Boolean,
    showQuotaReachedDialog: Boolean = false,
    maxDailySessions: Int = 0,
    showVoucherDialog: Boolean = false,
    expectedVoucherCode: String = "",
    onDismissStorageDialog: () -> Unit,
    onDismissQuotaDialog: () -> Unit = {},
    onDismissVoucherDialog: () -> Unit = {},
    onVoucherVerified: () -> Unit = {},
    onStartSession: () -> Unit,
    onOpenAdminPin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "home_breath")
    val iconScale by infiniteTransition.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "icon_scale"
    )

    val interactionSource = remember { MutableInteractionSource() }
    var isCornerPressed by remember { mutableStateOf(false) }

    LaunchedEffect(isCornerPressed) {
        if (isCornerPressed) {
            delay(3000L)
            isCornerPressed = false
            onOpenAdminPin()
        }
    }

    val bannerFile = remember(homeBannerPath) {
        homeBannerPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStartSession
            )
    ) {
        val isShortLandscape = maxWidth > maxHeight && maxHeight < 520.dp
        val isTablet = maxWidth >= 600.dp && maxHeight >= 520.dp

        if (bannerFile != null) {
            AsyncImage(
                model = bannerFile,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioPaperBg.copy(alpha = 0.78f))
            )
        } else {
            // Subtle ambient studio wash at the bottom for depth without clutter
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White,
                                Color.White,
                                StudioPaperBg
                            )
                        )
                    )
            )

            // Subtle warm studio accent circles in background corners
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 90.dp, y = (-70).dp)
                    .size(if (isTablet) 320.dp else 240.dp)
                    .background(CekrekYellow.copy(alpha = 0.14f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-100).dp, y = 80.dp)
                    .size(if (isTablet) 340.dp else 260.dp)
                    .background(CekrekCoral.copy(alpha = 0.10f), CircleShape)
            )
        }

        // Invisible top-left corner hotspot (0,0 -> 140dp): hold 3s to open Admin PIN.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(if (isShortLandscape) 110.dp else 140.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isCornerPressed = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                                if (event.changes.all { !it.pressed }) {
                                    break
                                }
                            }
                        } finally {
                            isCornerPressed = false
                        }
                    }
                }
        )

        val logoSize = when {
            isShortLandscape -> 96.dp
            isTablet -> 176.dp
            else -> 136.dp
        }
        val wordmarkMaxWidth = when {
            isShortLandscape -> 210.dp
            isTablet -> 320.dp
            else -> 250.dp
        }
        val wordmarkHeight = when {
            isShortLandscape -> 52.dp
            isTablet -> 84.dp
            else -> 66.dp
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (isTablet) 40.dp else 24.dp,
                    vertical = if (isShortLandscape) 16.dp else 28.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(R.drawable.app_logo_icon),
                contentDescription = stringResource(R.string.home_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(logoSize)
                    .scale(iconScale)
            )

            Spacer(modifier = Modifier.height(if (isShortLandscape) 10.dp else 16.dp))

            Image(
                painter = painterResource(R.drawable.app_logo_wordmark),
                contentDescription = stringResource(R.string.home_title),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = wordmarkMaxWidth)
                    .fillMaxWidth()
                    .height(wordmarkHeight)
            )

            Spacer(modifier = Modifier.height(if (isShortLandscape) 20.dp else 36.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = CekrekCoral,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .widthIn(min = 240.dp, max = if (isTablet) 420.dp else 340.dp)
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = if (isShortLandscape) 64.dp else 76.dp)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (isShortLandscape) 22.dp else 28.dp,
                        vertical = if (isShortLandscape) 14.dp else 18.dp
                    ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.home_touch_to_start),
                        style = if (isShortLandscape) {
                            MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.headlineMedium
                        },
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isShortLandscape) 12.dp else 18.dp))

            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MutedSlate,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showStorageBlockedDialog) {
        AlertDialog(
            onDismissRequest = onDismissStorageDialog,
            containerColor = StudioCardSurface,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ErrorCoral,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.home_storage_full_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.home_storage_full_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissStorageDialog,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_ok_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    if (showQuotaReachedDialog) {
        AlertDialog(
            onDismissRequest = onDismissQuotaDialog,
            containerColor = StudioCardSurface,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = CekrekCoral,
                    modifier = Modifier.size(48.dp)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.home_quota_reached_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.home_quota_reached_message, maxDailySessions),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissQuotaDialog,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_ok_button),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }

    if (showVoucherDialog) {
        VoucherEntryDialog(
            expectedCode = expectedVoucherCode,
            onDismiss = onDismissVoucherDialog,
            onSuccess = onVoucherVerified
        )
    }
}

@Composable
private fun VoucherEntryDialog(
    expectedCode: String,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var isWrong by remember { mutableStateOf(false) }
    val targetLen = expectedCode.length.coerceIn(4, 6)

    fun onDigit(d: String) {
        if (entered.length >= targetLen) return
        val next = entered + d
        entered = next
        isWrong = false
        if (next.length == targetLen) {
            if (next == expectedCode) {
                entered = ""
                onSuccess()
            } else {
                isWrong = true
                entered = ""
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = StudioCardSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            BoxWithConstraints {
                val compactKey = maxHeight < 520.dp
                val keyMinHeight = if (compactKey) 56.dp else 68.dp
                val keySpacing = if (compactKey) 8.dp else 10.dp

                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(if (compactKey) 18.dp else 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.home_voucher_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = CekrekNavy,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_voucher_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(targetLen) { idx ->
                            val filled = idx < entered.length
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(
                                        color = if (filled) CekrekCoral else StudioSoftSurface,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = if (filled) CekrekCoral else StudioBorder,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isWrong) stringResource(R.string.home_voucher_wrong) else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ErrorCoral,
                        modifier = Modifier.defaultMinSize(minHeight = 22.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(keySpacing)
                        ) {
                            row.forEach { digit ->
                                Button(
                                    onClick = { onDigit(digit) },
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    elevation = ButtonDefaults.buttonElevation(0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StudioPaperBg,
                                        contentColor = CekrekNavy
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = keyMinHeight)
                                ) {
                                    Text(
                                        text = digit,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(keySpacing))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keySpacing)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = keyMinHeight)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_pin_cancel),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MutedSlate,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { onDigit("0") },
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            elevation = ButtonDefaults.buttonElevation(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioPaperBg,
                                contentColor = CekrekNavy
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = keyMinHeight)
                        ) {
                            Text(
                                text = "0",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        OutlinedButton(
                            onClick = { entered = ""; isWrong = false },
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = keyMinHeight)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_pin_clear),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CekrekNavy,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
