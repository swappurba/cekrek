package com.photobooth.photobooth.ui.result

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.photobooth.photobooth.R
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import com.photobooth.photobooth.ui.theme.SuccessGreen
import com.photobooth.photobooth.util.ShareHelper
import java.io.File

@Composable
fun ResultScreen(
    viewModel: ResultViewModel,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val gifImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
    DisposableEffect(gifImageLoader) {
        onDispose { gifImageLoader.shutdown() }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ResultEvent.IdleTimeout -> onDone()
            }
        }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.saveToGallery()
        }
    }

    val handleSaveClick = {
        viewModel.onUserInteraction()
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.saveToGallery()
        }
    }

    val qrPageTitle = stringResource(R.string.result_qr_page_title)
    val qrDownloadLink = stringResource(R.string.result_qr_download_link)
    val shareChooserTitle = stringResource(R.string.result_share_chooser_title)

    val handleShareClick = {
        viewModel.onUserInteraction()
        runCatching {
            val intent = ShareHelper.buildShareIntent(
                context = context,
                resultFile = File(uiState.resultFilePath),
                chooserTitle = shareChooserTitle
            )
            context.startActivity(intent)
        }.onSuccess {
            viewModel.markShared()
        }.onFailure {
            viewModel.showShareError()
        }
        Unit
    }

    val thankYouText = uiState.customThankYouText.ifBlank {
        stringResource(R.string.result_default_thank_you)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
            .pointerInput(viewModel) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            viewModel.onUserInteraction()
                        }
                    }
                }
            }
            .padding(20.dp)
    ) {
        val isLandscape = maxWidth > maxHeight
        val isShortLandscape = maxHeight < 520.dp

        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FramedResultPrint(
                    resultFilePath = uiState.resultFilePath,
                    gifImageLoader = gifImageLoader,
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                )

                ResultControlsColumn(
                    thankYouText = thankYouText,
                    uiState = uiState,
                    compactLayout = isShortLandscape,
                    onSaveClick = handleSaveClick,
                    onPrintClick = viewModel::printPhoto,
                    onQrClick = { viewModel.openQrDownload(qrPageTitle, qrDownloadLink) },
                    onShareClick = handleShareClick,
                    onDoneClick = onDone,
                    modifier = Modifier
                        .weight(0.95f)
                        .widthIn(max = 480.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            val isCompactPhone = maxHeight < 680.dp
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (isCompactPhone) 12.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FramedResultPrint(
                    resultFilePath = uiState.resultFilePath,
                    gifImageLoader = gifImageLoader,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                )

                ResultControlsColumn(
                    thankYouText = thankYouText,
                    uiState = uiState,
                    compactLayout = isCompactPhone,
                    onSaveClick = handleSaveClick,
                    onPrintClick = viewModel::printPhoto,
                    onQrClick = { viewModel.openQrDownload(qrPageTitle, qrDownloadLink) },
                    onShareClick = handleShareClick,
                    onDoneClick = onDone,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                )
            }
        }
    }

    if (uiState.showPrintErrorDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPrintErrorDialog,
            containerColor = StudioCardSurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.result_print_error_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.result_print_error_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::printPhoto,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.capture_retry_button),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = viewModel::dismissPrintErrorDialog,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.result_qr_close_button),
                        style = MaterialTheme.typography.titleMedium,
                        color = CekrekNavy,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }

    val qrState = uiState.qrDialogState
    if (qrState != null) {
        QrDownloadDialog(
            qrState = qrState,
            onClose = viewModel::closeQrDownload
        )
    }
}

@Composable
private fun FramedResultPrint(
    resultFilePath: String,
    gifImageLoader: ImageLoader,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, StudioBorder),
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = File(resultFilePath),
                imageLoader = gifImageLoader,
                contentDescription = stringResource(R.string.result_preview_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioSoftSurface)
            )
        }
    }
}

@Composable
private fun ResultControlsColumn(
    thankYouText: String,
    uiState: ResultUiState,
    compactLayout: Boolean = false,
    onSaveClick: () -> Unit,
    onPrintClick: () -> Unit,
    onQrClick: () -> Unit,
    onShareClick: () -> Unit,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryBtnMinH = if (compactLayout) 60.dp else 70.dp
    val tileMinH = if (compactLayout) 62.dp else 72.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = thankYouText,
            style = if (compactLayout) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.headlineMedium
            },
            color = CekrekNavy,
            textAlign = TextAlign.Center
        )

        if (uiState.statusMessageRes != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .background(
                        color = (if (uiState.isStatusError) ErrorCoral else SuccessGreen).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(uiState.statusMessageRes),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (uiState.isStatusError) ErrorCoral else SuccessGreen,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(if (compactLayout) 10.dp else 14.dp))

        // Primary CTA: Simpan ke Galeri
        Button(
            onClick = onSaveClick,
            enabled = !uiState.isSaving && !uiState.isSaved,
            shape = RoundedCornerShape(20.dp),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = if (uiState.isSaved) 0.dp else 4.dp
            ),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (uiState.isSaved) SuccessGreen else CekrekCoral,
                contentColor = Color.White,
                disabledContainerColor = if (uiState.isSaved) SuccessGreen else CekrekCoral.copy(alpha = 0.65f),
                disabledContentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = primaryBtnMinH)
        ) {
            when {
                uiState.isSaving -> {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.result_saving_button),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                uiState.isSaved -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.result_saved_button),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.result_save_button),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3 equal utility tiles: Cetak | QR Unduh | Bagikan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ResultUtilityTile(
                icon = Icons.Rounded.Print,
                label = stringResource(R.string.result_print_button),
                minHeight = tileMinH,
                onClick = onPrintClick,
                modifier = Modifier.weight(1f)
            )
            ResultUtilityTile(
                icon = Icons.Rounded.QrCode2,
                label = stringResource(R.string.result_qr_button),
                minHeight = tileMinH,
                onClick = onQrClick,
                modifier = Modifier.weight(1f)
            )
            ResultUtilityTile(
                icon = Icons.Rounded.Share,
                label = stringResource(R.string.result_share_button),
                minHeight = tileMinH,
                onClick = onShareClick,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(if (compactLayout) 8.dp else 10.dp))

        OutlinedButton(
            onClick = onDoneClick,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, StudioBorder),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = StudioCardSurface,
                contentColor = CekrekNavy
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = primaryBtnMinH)
        ) {
            Icon(
                imageVector = Icons.Rounded.Done,
                contentDescription = null,
                tint = CekrekNavy,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.result_done_button),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = CekrekNavy,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(
                R.string.result_idle_countdown,
                uiState.idleRemainingSeconds
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedSlate,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ResultUtilityTile(
    icon: ImageVector,
    label: String,
    minHeight: androidx.compose.ui.unit.Dp = 74.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, StudioBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = StudioCardSurface,
            contentColor = CekrekNavy
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
        modifier = modifier.defaultMinSize(minHeight = minHeight)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CekrekNavy,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = CekrekNavy,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QrDownloadDialog(
    qrState: QrDialogState,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = StudioCardSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shadowElevation = 8.dp,
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            BoxWithConstraints {
                val qrBoxSize = if (maxHeight < 520.dp) 180.dp else 240.dp
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.result_qr_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = CekrekNavy,
                        textAlign = TextAlign.Center
                    )

                    when (qrState) {
                        QrDialogState.Loading -> {
                            CircularProgressIndicator(
                                color = CekrekCoral,
                                trackColor = StudioSoftSurface,
                                modifier = Modifier.size(56.dp)
                            )
                        }

                        QrDialogState.NoNetwork -> {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .background(ErrorCoral.copy(alpha = 0.12f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = ErrorCoral,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.result_qr_no_network),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MutedSlate,
                                textAlign = TextAlign.Center
                            )
                        }

                        is QrDialogState.Ready -> {
                            Box(
                                modifier = Modifier
                                    .background(
                                        color = if (qrState.isGoogleDriveLink) {
                                            SuccessGreen.copy(alpha = 0.12f)
                                        } else {
                                            StudioSoftSurface
                                        },
                                        shape = RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (qrState.isGoogleDriveLink) {
                                            R.string.result_qr_drive_badge
                                        } else {
                                            R.string.result_qr_local_badge
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (qrState.isGoogleDriveLink) SuccessGreen else CekrekNavy
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(qrBoxSize)
                                    .background(Color.White, RoundedCornerShape(20.dp))
                                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp))
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = qrState.qrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.result_qr_title),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = stringResource(
                                    if (qrState.isGoogleDriveLink) {
                                        R.string.result_qr_drive_instruction
                                    } else {
                                        R.string.result_qr_instruction
                                    }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate,
                                textAlign = TextAlign.Center
                            )
                            if (qrState.isGoogleDriveLink) {
                                Text(
                                    text = qrState.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CekrekNavy.copy(alpha = 0.7f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onClose,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CekrekCoral,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.result_qr_close_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
