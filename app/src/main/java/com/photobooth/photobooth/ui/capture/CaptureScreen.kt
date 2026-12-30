package com.photobooth.photobooth.ui.capture

import android.view.TextureView
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photobooth.photobooth.R
import com.photobooth.photobooth.camera.CameraBackend
import com.photobooth.photobooth.camera.CameraController
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.CekrekYellow
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.ViewfinderDarkBg

@Composable
fun CaptureScreen(
    viewModel: CaptureViewModel,
    cameraController: CameraController,
    slotAspectRatio: Float? = null,
    onCompleted: (List<String>) -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeBackend by cameraController.activeBackend.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    var bindGeneration by remember { mutableIntStateOf(0) }

    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val uvcTextureView = remember(context) {
        TextureView(context)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CaptureEvent.PhotosCaptured -> onCompleted(event.photoPaths)
            }
        }
    }

    LaunchedEffect(
        lifecycleOwner,
        uiState.isSettingsLoaded,
        uiState.settings.cameraFacing,
        uiState.settings.mirrorPreview,
        bindGeneration
    ) {
        if (!uiState.isSettingsLoaded) return@LaunchedEffect
        cameraController.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            uvcTextureView = uvcTextureView,
            facing = uiState.settings.cameraFacing,
            mirrorPreview = uiState.settings.mirrorPreview,
            forceReconnect = bindGeneration > 0
        )
    }

    DisposableEffect(cameraController) {
        onDispose {
            cameraController.unbind()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ViewfinderDarkBg)
    ) {
        val isShortLandscape = maxWidth > maxHeight && maxHeight < 520.dp
        val isTablet = maxWidth >= 600.dp && maxHeight >= 520.dp

        if (activeBackend == CameraBackend.UVC || activeBackend == CameraBackend.USB_PTP) {
            AndroidView(
                factory = { uvcTextureView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Slot aspect-ratio framing guide + corner brackets when live camera is running
        if (uiState.phase != CapturePhase.ERROR) {
            if (uiState.settings.framingGuideEnabled && slotAspectRatio != null && slotAspectRatio > 0f) {
                FramingGuideOverlay(
                    targetAspect = slotAspectRatio,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ViewfinderCornerGuides(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isShortLandscape) 16.dp else 24.dp)
                )
            }
        }

        // Top floating status pills during countdown, ready state, or strip inter-shot pause
        if (uiState.phase != CapturePhase.ERROR) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 6.dp else 10.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        top = if (isShortLandscape) 14.dp else 28.dp,
                        start = 20.dp,
                        end = 20.dp
                    )
            ) {
                if (uiState.displayTotalPhotos > 1) {
                    Surface(
                        color = CekrekYellow,
                        shape = RoundedCornerShape(50),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = stringResource(
                                R.string.capture_photo_progress,
                                uiState.displayPhotoNumber,
                                uiState.displayTotalPhotos
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = CekrekNavy,
                            modifier = Modifier.padding(
                                horizontal = if (isShortLandscape) 18.dp else 24.dp,
                                vertical = if (isShortLandscape) 6.dp else 10.dp
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .background(
                            color = ViewfinderDarkBg.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(50)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(
                            horizontal = if (isShortLandscape) 18.dp else 24.dp,
                            vertical = if (isShortLandscape) 6.dp else 10.dp
                        )
                ) {
                    Text(
                        text = stringResource(
                            when {
                                uiState.phase == CapturePhase.BETWEEN_SHOTS ->
                                    R.string.capture_next_pose
                                uiState.countdownValue == 1 ->
                                    R.string.capture_smile
                                else ->
                                    R.string.capture_get_ready
                            }
                        ),
                        style = if (isShortLandscape) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        color = Color.White
                    )
                }
            }
        }

        // Crisp central studio countdown ring (3-2-1)
        val countdown = uiState.countdownValue
        if (uiState.phase == CapturePhase.COUNTDOWN && countdown != null) {
            val ringSize = when {
                isShortLandscape -> 132.dp
                isTablet -> 208.dp
                else -> 176.dp
            }
            val digitSize = when {
                isShortLandscape -> 72.sp
                isTablet -> 114.sp
                else -> 96.sp
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(ringSize)
                    .background(
                        color = ViewfinderDarkBg.copy(alpha = 0.56f),
                        shape = CircleShape
                    )
                    .border(
                        width = 3.dp,
                        color = if (countdown == 1) CekrekCoral else Color.White.copy(alpha = 0.85f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = countdown,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.78f, animationSpec = tween(180)) +
                            fadeIn(animationSpec = tween(150)))
                            .togetherWith(fadeOut(animationSpec = tween(100)))
                    },
                    label = "countdown_digit"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        color = if (digit == 1) CekrekYellow else Color.White,
                        fontSize = digitSize,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // 150 ms white flash overlay
        AnimatedVisibility(
            visible = uiState.isFlashing,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
            )
        }

        // Light studio error overlay with Retry (>= 72dp) and Back to Home (>= 72dp)
        if (uiState.phase == CapturePhase.ERROR) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ViewfinderDarkBg.copy(alpha = 0.86f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = StudioCardSurface,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .background(ErrorCoral.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = ErrorCoral,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = stringResource(
                                uiState.errorTitleRes ?: R.string.capture_camera_error_title
                            ),
                            style = MaterialTheme.typography.headlineMedium,
                            color = CekrekNavy,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(
                                uiState.errorMessageRes ?: R.string.capture_camera_error_message
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedSlate,
                            textAlign = TextAlign.Center
                        )
                        if (!uiState.errorDetail.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = uiState.errorDetail.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onBackHome,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.5.dp, StudioBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 72.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.capture_back_home_button),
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
                                onClick = {
                                    viewModel.prepareForReconnect()
                                    bindGeneration++
                                },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CekrekCoral,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 72.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.capture_retry_button),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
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

@Composable
private fun FramingGuideOverlay(
    targetAspect: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val pad = 28.dp.toPx()
        val availW = (size.width - pad * 2).coerceAtLeast(1f)
        val availH = (size.height - pad * 2).coerceAtLeast(1f)

        val guideW: Float
        val guideH: Float
        if (availW / availH > targetAspect) {
            guideH = availH
            guideW = guideH * targetAspect
        } else {
            guideW = availW
            guideH = guideW / targetAspect
        }

        val left = (size.width - guideW) / 2f
        val top = (size.height - guideH) / 2f
        val right = left + guideW
        val bottom = top + guideH

        val scrim = Color.Black.copy(alpha = 0.45f)
        drawRect(scrim, Offset.Zero, Size(size.width, top))
        drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
        drawRect(scrim, Offset(0f, top), Size(left, guideH))
        drawRect(scrim, Offset(right, top), Size(size.width - right, guideH))

        val strokePx = 2.5.dp.toPx()
        val armPx = 26.dp.toPx().coerceAtMost(minOf(guideW, guideH) * 0.25f)
        val guideColor = Color.White.copy(alpha = 0.85f)

        drawLine(guideColor, Offset(left, top), Offset(left + armPx, top), strokePx, StrokeCap.Round)
        drawLine(guideColor, Offset(left, top), Offset(left, top + armPx), strokePx, StrokeCap.Round)

        drawLine(guideColor, Offset(right - armPx, top), Offset(right, top), strokePx, StrokeCap.Round)
        drawLine(guideColor, Offset(right, top), Offset(right, top + armPx), strokePx, StrokeCap.Round)

        drawLine(guideColor, Offset(left, bottom), Offset(left + armPx, bottom), strokePx, StrokeCap.Round)
        drawLine(guideColor, Offset(left, bottom - armPx), Offset(left, bottom), strokePx, StrokeCap.Round)

        drawLine(guideColor, Offset(right - armPx, bottom), Offset(right, bottom), strokePx, StrokeCap.Round)
        drawLine(guideColor, Offset(right, bottom - armPx), Offset(right, bottom), strokePx, StrokeCap.Round)
    }
}

@Composable
private fun ViewfinderCornerGuides(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokePx = 2.dp.toPx()
        val armPx = 26.dp.toPx()
        val guideColor = Color.White.copy(alpha = 0.45f)

        // Top-left
        drawLine(guideColor, Offset(0f, 0f), Offset(armPx, 0f), strokeWidth = strokePx, cap = StrokeCap.Round)
        drawLine(guideColor, Offset(0f, 0f), Offset(0f, armPx), strokeWidth = strokePx, cap = StrokeCap.Round)

        // Top-right
        drawLine(guideColor, Offset(size.width - armPx, 0f), Offset(size.width, 0f), strokeWidth = strokePx, cap = StrokeCap.Round)
        drawLine(guideColor, Offset(size.width, 0f), Offset(size.width, armPx), strokeWidth = strokePx, cap = StrokeCap.Round)

        // Bottom-left
        drawLine(guideColor, Offset(0f, size.height), Offset(armPx, size.height), strokeWidth = strokePx, cap = StrokeCap.Round)
        drawLine(guideColor, Offset(0f, size.height - armPx), Offset(0f, size.height), strokeWidth = strokePx, cap = StrokeCap.Round)

        // Bottom-right
        drawLine(guideColor, Offset(size.width - armPx, size.height), Offset(size.width, size.height), strokeWidth = strokePx, cap = StrokeCap.Round)
        drawLine(guideColor, Offset(size.width, size.height - armPx), Offset(size.width, size.height), strokeWidth = strokePx, cap = StrokeCap.Round)
    }
}
