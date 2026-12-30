package com.photobooth.photobooth.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.photobooth.photobooth.R
import com.photobooth.photobooth.data.repository.SessionStats
import com.photobooth.photobooth.data.settings.CameraFacing
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.LutFilter
import com.photobooth.photobooth.domain.model.Session
import com.photobooth.photobooth.domain.model.StickerOption
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.domain.model.UploadStatus
import com.photobooth.photobooth.ui.result.QrDownloadDialog
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import com.photobooth.photobooth.ui.theme.SuccessGreen
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminScreen(
    viewModel: AdminViewModel,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg),
        contentAlignment = Alignment.TopCenter
    ) {
        val isTablet = maxWidth >= 640.dp
        val isCompactPhone = maxWidth < 400.dp

        Column(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxSize()
                .padding(
                    horizontal = if (isTablet) 28.dp else 16.dp,
                    vertical = if (isTablet) 20.dp else 14.dp
                )
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_title),
                        style = if (isCompactPhone) {
                            MaterialTheme.typography.headlineMedium
                        } else {
                            MaterialTheme.typography.headlineLarge
                        },
                        color = CekrekNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (uiState.isStorageLow) {
                                    ErrorCoral.copy(alpha = 0.12f)
                                } else {
                                    StudioSoftSurface
                                },
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (uiState.isStorageLow) R.string.admin_storage_warning else R.string.admin_storage_info,
                                uiState.availableMegabytes
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (uiState.isStorageLow) ErrorCoral else MutedSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, StudioBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StudioCardSurface,
                        contentColor = CekrekNavy
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 52.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = null,
                        tint = CekrekNavy,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.admin_exit_button),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = CekrekNavy,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

        if (uiState.isStorageLow) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = ErrorCoral.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = ErrorCoral
                    )
                    Text(
                        text = stringResource(R.string.admin_storage_warning, uiState.availableMegabytes),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = ErrorCoral
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Modern Studio Pill Tabs (>= 72dp height)
        Surface(
            color = StudioSoftSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_templates),
                    selected = uiState.selectedTab == AdminTab.TEMPLATES,
                    onClick = { viewModel.selectTab(AdminTab.TEMPLATES) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_luts),
                    selected = uiState.selectedTab == AdminTab.LUTS,
                    onClick = { viewModel.selectTab(AdminTab.LUTS) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_gallery),
                    selected = uiState.selectedTab == AdminTab.GALLERY,
                    onClick = { viewModel.selectTab(AdminTab.GALLERY) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_session),
                    selected = uiState.selectedTab == AdminTab.SESSION,
                    onClick = { viewModel.selectTab(AdminTab.SESSION) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_output),
                    selected = uiState.selectedTab == AdminTab.OUTPUT,
                    onClick = { viewModel.selectTab(AdminTab.OUTPUT) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_stats),
                    selected = uiState.selectedTab == AdminTab.STATS,
                    onClick = { viewModel.selectTab(AdminTab.STATS) }
                )
                AdminTabButton(
                    label = stringResource(R.string.admin_tab_security),
                    selected = uiState.selectedTab == AdminTab.SECURITY,
                    onClick = { viewModel.selectTab(AdminTab.SECURITY) }
                )
            }
        }

        val feedbackRes = uiState.feedbackMessageRes
        if (feedbackRes != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val feedbackText = if (uiState.feedbackFormatArg != null) {
                stringResource(feedbackRes, uiState.feedbackFormatArg!!)
            } else {
                stringResource(feedbackRes)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = (if (uiState.isFeedbackError) ErrorCoral else SuccessGreen).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = feedbackText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (uiState.isFeedbackError) ErrorCoral else SuccessGreen
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f)) {
            when (uiState.selectedTab) {
                AdminTab.TEMPLATES -> TemplatesTab(
                    templates = uiState.templates,
                    showBundledTemplates = uiState.settings.showBundledTemplates,
                    disabledTemplateIds = uiState.settings.disabledTemplateIds,
                    onToggleBundledTemplates = viewModel::setShowBundledTemplates,
                    onToggleTemplateEnabled = viewModel::toggleTemplateEnabled,
                    onImportTemplate = viewModel::importTemplate,
                    onEditTemplate = viewModel::openSlotEditor,
                    onDeleteTemplate = viewModel::deleteTemplate
                )

                AdminTab.LUTS -> LutsAndAssetsTab(
                    luts = uiState.luts,
                    lockedLutId = uiState.settings.lockedLutId,
                    customStickers = uiState.customStickers,
                    homeBannerPath = uiState.settings.homeBannerPath,
                    onImportLut = viewModel::importLut,
                    onToggleLockLut = viewModel::toggleLockLut,
                    onDeleteLut = viewModel::deleteLut,
                    onImportSticker = viewModel::importCustomSticker,
                    onDeleteSticker = viewModel::deleteCustomSticker,
                    onImportBanner = viewModel::importHomeBanner,
                    onResetBanner = viewModel::resetHomeBanner
                )

                AdminTab.GALLERY -> {
                    val qrTitle = stringResource(R.string.result_qr_page_title)
                    val qrLabel = stringResource(R.string.result_qr_download_link)
                    GallerySessionsTab(
                        sessions = uiState.sessions,
                        onReprint = viewModel::reprintSession,
                        onOpenQr = { session ->
                            viewModel.openSessionQr(session, qrTitle, qrLabel)
                        }
                    )
                }

                AdminTab.SESSION -> SessionSettingsTab(
                    settings = uiState.settings,
                    onSave = viewModel::saveSessionSettings
                )

                AdminTab.OUTPUT -> OutputSettingsTab(
                    settings = uiState.settings,
                    appPackageName = uiState.appPackageName,
                    appSha1Fingerprint = uiState.appSha1Fingerprint,
                    pendingDriveUploads = uiState.pendingDriveUploads,
                    failedDriveUploads = uiState.failedDriveUploads,
                    onConnectDrive = viewModel::buildDriveSignInIntent,
                    onDriveSignInResult = viewModel::handleDriveSignInResult,
                    onDisconnectDrive = viewModel::disconnectDriveAccount,
                    onRetryDriveUploads = viewModel::retryDriveUploads,
                    onSha1Copied = viewModel::showSha1CopiedFeedback,
                    onSave = viewModel::saveOutputSettings
                )

                AdminTab.STATS -> StatsTab(stats = uiState.stats)

                AdminTab.SECURITY -> SecuritySettingsTab(
                    settings = uiState.settings,
                    onToggleKioskMode = viewModel::setKioskMode,
                    onSaveAccessRules = viewModel::saveEventAccessSettings,
                    onChangePin = viewModel::changeAdminPin
                )
            }
        }
    }
    }

    val editing = uiState.editingTemplate
    if (editing != null) {
        TemplateSlotEditorDialog(
            template = editing,
            onDismiss = viewModel::closeSlotEditor,
            onSave = { name, orientation, slots ->
                viewModel.saveEditedTemplate(editing, name, orientation, slots)
            }
        )
    }

    val galleryQr = uiState.galleryQrState
    if (galleryQr != null) {
        QrDownloadDialog(
            qrState = galleryQr,
            onClose = viewModel::closeSessionQr
        )
    }
}

@Composable
private fun AdminTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) CekrekNavy else StudioCardSurface.copy(alpha = 0.65f),
        contentColor = if (selected) Color.White else CekrekNavy,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier.defaultMinSize(minHeight = 50.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TemplatesTab(
    templates: List<Template>,
    showBundledTemplates: Boolean,
    disabledTemplateIds: Set<String>,
    onToggleBundledTemplates: (Boolean) -> Unit,
    onToggleTemplateEnabled: (Template, Boolean) -> Unit,
    onImportTemplate: (String, android.net.Uri) -> Unit,
    onEditTemplate: (Template) -> Unit,
    onDeleteTemplate: (Template) -> Unit
) {
    var showNamePrompt by remember { mutableStateOf(false) }
    var pendingName by remember { mutableStateOf("") }

    val pngPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingName.isNotBlank()) {
            onImportTemplate(pendingName, uri)
            pendingName = ""
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = { showNamePrompt = true },
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.admin_template_import_button),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Global switch to hide/show all built-in templates with one tap.
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioCardSurface,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.admin_template_show_bundled_title),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = CekrekNavy
                    )
                    Text(
                        text = stringResource(R.string.admin_template_show_bundled_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSlate
                    )
                }
                Switch(
                    checked = showBundledTemplates,
                    onCheckedChange = onToggleBundledTemplates,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = CekrekCoral,
                        checkedThumbColor = Color.White
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 560.dp

            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(templates, key = { it.id }) { template ->
                    val blockedByBundledSwitch = template.isBundled && !showBundledTemplates
                    val isIndividuallyEnabled = template.id !in disabledTemplateIds
                    val isActive = !blockedByBundledSwitch && isIndividuallyEnabled

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = StudioCardSurface,
                        border = BorderStroke(1.dp, StudioBorder),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isActive) 1f else 0.58f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isWide) 84.dp else 72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(StudioSoftSurface)
                                        .padding(6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = template.overlayCoilModel(),
                                        contentDescription = template.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = template.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = CekrekNavy,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val badge = stringResource(
                                        if (template.isBundled) {
                                            R.string.admin_template_bundled_badge
                                        } else {
                                            R.string.admin_template_custom_badge
                                        }
                                    )
                                    val slotCount = stringResource(
                                        R.string.template_slot_count,
                                        template.slots.size
                                    )
                                    val statusSuffix = if (isActive) {
                                        ""
                                    } else {
                                        " • ${stringResource(R.string.admin_template_disabled_badge)}"
                                    }
                                    Text(
                                        text = "$badge • $slotCount • ${template.canvasWidth}×${template.canvasHeight}$statusSuffix",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isActive) MutedSlate else ErrorCoral
                                    )
                                }

                                if (isWide && !template.isBundled) {
                                    TemplateItemActions(
                                        onEdit = { onEditTemplate(template) },
                                        onDelete = { onDeleteTemplate(template) }
                                    )
                                }

                                Switch(
                                    checked = isActive,
                                    enabled = !blockedByBundledSwitch,
                                    onCheckedChange = { checked ->
                                        onToggleTemplateEnabled(template, checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = CekrekCoral,
                                        checkedThumbColor = Color.White
                                    )
                                )
                            }

                            if (!isWide && !template.isBundled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onEditTemplate(template) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, StudioBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            tint = CekrekNavy,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.admin_template_edit_button),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = CekrekNavy,
                                            maxLines = 1
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onDeleteTemplate(template) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.admin_template_delete_button),
                                            tint = ErrorCoral,
                                            modifier = Modifier.size(20.dp)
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

    if (showNamePrompt) {
        AlertDialog(
            onDismissRequest = { showNamePrompt = false },
            containerColor = StudioCardSurface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = stringResource(R.string.admin_template_name_prompt),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy
                )
            },
            text = {
                OutlinedTextField(
                    value = pendingName,
                    onValueChange = { pendingName = it },
                    placeholder = {
                        Text(text = stringResource(R.string.admin_template_name_hint))
                    },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNamePrompt = false
                        pngPickerLauncher.launch(arrayOf("image/png"))
                    },
                    enabled = pendingName.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekCoral,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_template_pick_png),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showNamePrompt = false },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_slot_cancel_button),
                        style = MaterialTheme.typography.titleMedium,
                        color = CekrekNavy,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }
}

@Composable
private fun TemplateItemActions(
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = onEdit,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StudioBorder),
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.defaultMinSize(minHeight = 52.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                tint = CekrekNavy,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.admin_template_edit_button),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = CekrekNavy,
                maxLines = 1,
                softWrap = false
            )
        }
        OutlinedButton(
            onClick = onDelete,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.defaultMinSize(minHeight = 52.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.admin_template_delete_button),
                tint = ErrorCoral
            )
        }
    }
}

@Composable
private fun LutsAndAssetsTab(
    luts: List<LutFilter>,
    lockedLutId: String,
    customStickers: List<StickerOption>,
    homeBannerPath: String,
    onImportLut: (String, android.net.Uri) -> Unit,
    onToggleLockLut: (String) -> Unit,
    onDeleteLut: (LutFilter) -> Unit,
    onImportSticker: (String, android.net.Uri) -> Unit,
    onDeleteSticker: (StickerOption) -> Unit,
    onImportBanner: (android.net.Uri) -> Unit,
    onResetBanner: () -> Unit
) {
    var showLutNamePrompt by remember { mutableStateOf(false) }
    var pendingLutName by remember { mutableStateOf("") }
    var showStickerNamePrompt by remember { mutableStateOf(false) }
    var pendingStickerName by remember { mutableStateOf("") }

    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingLutName.isNotBlank()) {
            onImportLut(pendingLutName, uri)
            pendingLutName = ""
        }
    }
    val stickerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pendingStickerName.isNotBlank()) {
            onImportSticker(pendingStickerName, uri)
            pendingStickerName = ""
        }
    }
    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportBanner(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Button(
            onClick = { showLutNamePrompt = true },
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.admin_lut_import_button),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }

        if (luts.isEmpty()) {
            Surface(
                color = StudioCardSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.admin_lut_empty_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            luts.forEach { lut ->
                val isLocked = lut.id == lockedLutId
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioCardSurface,
                    border = BorderStroke(if (isLocked) 2.dp else 1.dp, if (isLocked) CekrekCoral else StudioBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val swatchColors = if (lut.swatchColorsArgb.size >= 2) {
                                lut.swatchColorsArgb.map { Color(it) }
                            } else {
                                listOf(CekrekNavy, CekrekCoral)
                            }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(swatchColors))
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lut.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = CekrekNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(
                                        R.string.admin_lut_meta_format,
                                        lut.sourceFormat.name,
                                        lut.gridSize
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSlate
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onToggleLockLut(lut.id) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isLocked) CekrekCoral else StudioBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isLocked) CekrekCoral.copy(alpha = 0.1f) else StudioPaperBg
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = if (isLocked) CekrekCoral else CekrekNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isLocked) R.string.admin_lut_unlock_button else R.string.admin_lut_lock_button
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isLocked) CekrekCoral else CekrekNavy,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { onDeleteLut(lut) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.admin_template_delete_button),
                                    tint = ErrorCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Custom Stickers section
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_sticker_section_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = CekrekNavy
                )
                Button(
                    onClick = { showStickerNamePrompt = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekNavy,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.EmojiEmotions, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.admin_sticker_import_button),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
                customStickers.forEach { sticker ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioPaperBg, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = sticker.coilModel,
                            contentDescription = sticker.label,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = sticker.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = CekrekNavy,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onDeleteSticker(sticker) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
                            modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = ErrorCoral
                            )
                        }
                    }
                }
            }
        }

        // Custom Home Event Banner section
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_banner_section_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = CekrekNavy
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { bannerPickerLauncher.launch(arrayOf("image/*")) },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CekrekNavy,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 56.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.admin_banner_pick_button),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (homeBannerPath.isNotBlank()) {
                        OutlinedButton(
                            onClick = onResetBanner,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 56.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_banner_reset_button),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ErrorCoral,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLutNamePrompt) {
        NamePromptDialog(
            title = stringResource(R.string.admin_lut_name_prompt),
            hint = stringResource(R.string.admin_lut_name_hint),
            confirmLabel = stringResource(R.string.admin_lut_pick_file),
            name = pendingLutName,
            onNameChange = { pendingLutName = it },
            onDismiss = { showLutNamePrompt = false },
            onConfirm = {
                showLutNamePrompt = false
                lutPickerLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    if (showStickerNamePrompt) {
        NamePromptDialog(
            title = stringResource(R.string.admin_sticker_name_prompt),
            hint = stringResource(R.string.admin_sticker_name_hint),
            confirmLabel = stringResource(R.string.admin_template_pick_png),
            name = pendingStickerName,
            onNameChange = { pendingStickerName = it },
            onDismiss = { showStickerNamePrompt = false },
            onConfirm = {
                showStickerNamePrompt = false
                stickerPickerLauncher.launch(arrayOf("image/png"))
            }
        )
    }
}

@Composable
private fun NamePromptDialog(
    title: String,
    hint: String,
    confirmLabel: String,
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCardSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = CekrekNavy
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = { Text(text = hint) },
                singleLine = true,
                colors = studioTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CekrekCoral,
                    contentColor = Color.White
                ),
                modifier = Modifier.defaultMinSize(minHeight = 72.dp)
            ) {
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.defaultMinSize(minHeight = 72.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_slot_cancel_button),
                    style = MaterialTheme.typography.titleMedium,
                    color = CekrekNavy,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    )
}

@Composable
private fun GallerySessionsTab(
    sessions: List<Session>,
    onReprint: (Session) -> Unit,
    onOpenQr: (Session) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    if (sessions.isEmpty()) {
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = MutedSlate,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = stringResource(R.string.admin_gallery_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedSlate
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 680.dp) 2 else 1
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(sessions, key = { it.id }) { session ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StudioCardSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = File(session.resultPath),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(StudioSoftSurface)
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            val modeLabel = when (session.mode) {
                                CaptureMode.SINGLE -> stringResource(R.string.mode_single_title)
                                CaptureMode.STRIP -> stringResource(R.string.mode_strip_title)
                                CaptureMode.GIF -> stringResource(R.string.mode_gif_title)
                            }
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = CekrekNavy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dateFmt.format(Date(session.createdAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSlate
                            )
                            val badges = buildList {
                                if (session.printed) add(stringResource(R.string.admin_gallery_printed_badge))
                                if (session.uploadStatus == UploadStatus.UPLOADED) {
                                    add(stringResource(R.string.admin_gallery_drive_badge))
                                }
                            }
                            if (badges.isNotEmpty()) {
                                Text(
                                    text = badges.joinToString(" • "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SuccessGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onReprint(session) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Print,
                                    contentDescription = stringResource(R.string.admin_gallery_reprint_button),
                                    tint = CekrekNavy,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            OutlinedButton(
                                onClick = { onOpenQr(session) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CekrekCoral.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = stringResource(R.string.admin_gallery_qr_button),
                                    tint = CekrekCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.admin_gallery_qr_button),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CekrekCoral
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
private fun TemplateSlotEditorDialog(
    template: Template,
    onDismiss: () -> Unit,
    onSave: (String, TemplateOrientation, List<TemplateSlot>) -> Unit
) {
    var name by remember(template) { mutableStateOf(template.name) }
    var orientation by remember(template) { mutableStateOf(template.orientation) }

    data class EditableSlotText(
        val x: String,
        val y: String,
        val width: String,
        val height: String
    )

    val slotInputs = remember(template) {
        mutableStateListOf<EditableSlotText>().apply {
            template.slots.forEach { s ->
                add(
                    EditableSlotText(
                        x = s.x.toString(),
                        y = s.y.toString(),
                        width = s.width.toString(),
                        height = s.height.toString()
                    )
                )
            }
        }
    }

    val parsedSlots = slotInputs.map { input ->
        TemplateSlot(
            x = input.x.toIntOrNull() ?: 0,
            y = input.y.toIntOrNull() ?: 0,
            width = input.width.toIntOrNull() ?: 0,
            height = input.height.toIntOrNull() ?: 0
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = StudioCardSurface,
            border = BorderStroke(1.dp, StudioBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_slot_editor_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CekrekNavy
                )

                Text(
                    text = stringResource(
                        R.string.admin_slot_preview_hint,
                        template.canvasWidth,
                        template.canvasHeight
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )

                // Live visual preview of overlay + slot boxes
                val aspect = template.canvasWidth.toFloat() / template.canvasHeight.toFloat()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .background(StudioSoftSurface, RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.aspectRatio(aspect)) {
                        AsyncImage(
                            model = template.overlayCoilModel(),
                            contentDescription = template.name,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val scaleX = size.width / template.canvasWidth.toFloat()
                            val scaleY = size.height / template.canvasHeight.toFloat()
                            parsedSlots.forEach { slot ->
                                if (slot.width > 0 && slot.height > 0) {
                                    val topLeft = Offset(slot.x * scaleX, slot.y * scaleY)
                                    val rectSize = Size(slot.width * scaleX, slot.height * scaleY)
                                    drawRect(
                                        color = Color(0x44F45B3E),
                                        topLeft = topLeft,
                                        size = rectSize
                                    )
                                    drawRect(
                                        color = CekrekCoral,
                                        topLeft = topLeft,
                                        size = rectSize,
                                        style = Stroke(width = 4f)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.admin_template_name_prompt)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioChoiceButton(
                        label = stringResource(R.string.template_orientation_portrait),
                        selected = orientation == TemplateOrientation.PORTRAIT,
                        onClick = { orientation = TemplateOrientation.PORTRAIT },
                        modifier = Modifier.weight(1f)
                    )
                    StudioChoiceButton(
                        label = stringResource(R.string.template_orientation_landscape),
                        selected = orientation == TemplateOrientation.LANDSCAPE,
                        onClick = { orientation = TemplateOrientation.LANDSCAPE },
                        modifier = Modifier.weight(1f)
                    )
                }

                slotInputs.forEachIndexed { index, slot ->
                    Surface(
                        color = StudioPaperBg,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_slot_label, index + 1),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CekrekNavy
                                )
                                if (slotInputs.size > 1) {
                                    OutlinedButton(
                                        onClick = { slotInputs.removeAt(index) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f)),
                                        modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_slot_remove_button),
                                            color = ErrorCoral,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SlotNumberField(
                                    label = stringResource(R.string.admin_slot_x),
                                    value = slot.x,
                                    onValueChange = { slotInputs[index] = slot.copy(x = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                SlotNumberField(
                                    label = stringResource(R.string.admin_slot_y),
                                    value = slot.y,
                                    onValueChange = { slotInputs[index] = slot.copy(y = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                SlotNumberField(
                                    label = stringResource(R.string.admin_slot_width),
                                    value = slot.width,
                                    onValueChange = { slotInputs[index] = slot.copy(width = it) },
                                    modifier = Modifier.weight(1f)
                                )
                                SlotNumberField(
                                    label = stringResource(R.string.admin_slot_height),
                                    value = slot.height,
                                    onValueChange = { slotInputs[index] = slot.copy(height = it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        slotInputs.add(
                            EditableSlotText(
                                x = "100",
                                y = "100",
                                width = (template.canvasWidth / 2).toString(),
                                height = (template.canvasHeight / 3).toString()
                            )
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = CekrekNavy)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.admin_slot_add_button),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CekrekNavy,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_slot_cancel_button),
                            style = MaterialTheme.typography.titleMedium,
                            color = CekrekNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = { onSave(name, orientation, parsedSlots) },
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
                            text = stringResource(R.string.admin_slot_save_button),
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

@Composable
private fun SlotNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() }) },
        label = { Text(label) },
        singleLine = true,
        colors = studioTextFieldColors(),
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun SessionSettingsTab(
    settings: PhotoboothSettings,
    onSave: (Int, Int, CameraFacing, Boolean, Boolean, Boolean, Int) -> Unit
) {
    var countdown by remember(settings) { mutableIntStateOf(settings.countdownSeconds) }
    var photosPerSession by remember(settings) { mutableIntStateOf(settings.photosPerSession) }
    var cameraFacing by remember(settings) { mutableStateOf(settings.cameraFacing) }
    var mirrorPreview by remember(settings) { mutableStateOf(settings.mirrorPreview) }
    var soundEffectsEnabled by remember(settings) { mutableStateOf(settings.soundEffectsEnabled) }
    var framingGuideEnabled by remember(settings) { mutableStateOf(settings.framingGuideEnabled) }
    var idleTimeout by remember(settings) { mutableIntStateOf(settings.idleTimeoutSeconds) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StepperSettingRow(
            label = stringResource(R.string.admin_session_countdown),
            value = countdown,
            onDecrement = { if (countdown > 1) countdown-- },
            onIncrement = { if (countdown < 10) countdown++ }
        )

        StepperSettingRow(
            label = stringResource(R.string.admin_session_photos),
            value = photosPerSession,
            onDecrement = { if (photosPerSession > 1) photosPerSession-- },
            onIncrement = { if (photosPerSession < 4) photosPerSession++ }
        )

        StepperSettingRow(
            label = stringResource(R.string.admin_session_idle_timeout),
            value = idleTimeout,
            onDecrement = { if (idleTimeout > 5) idleTimeout -= 5 },
            onIncrement = { if (idleTimeout < 180) idleTimeout += 5 }
        )

        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_session_camera),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = CekrekNavy
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioChoiceButton(
                        label = stringResource(R.string.admin_camera_front),
                        selected = cameraFacing == CameraFacing.FRONT,
                        onClick = { cameraFacing = CameraFacing.FRONT },
                        modifier = Modifier.weight(1f)
                    )
                    StudioChoiceButton(
                        label = stringResource(R.string.admin_camera_back),
                        selected = cameraFacing == CameraFacing.BACK,
                        onClick = { cameraFacing = CameraFacing.BACK },
                        modifier = Modifier.weight(1f)
                    )
                }
                StudioChoiceButton(
                    label = stringResource(R.string.admin_camera_external),
                    selected = cameraFacing == CameraFacing.EXTERNAL,
                    onClick = { cameraFacing = CameraFacing.EXTERNAL },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.admin_camera_external_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )
            }
        }

        StudioSwitchCard(
            label = stringResource(R.string.admin_session_mirror),
            checked = mirrorPreview,
            onCheckedChange = { mirrorPreview = it }
        )

        StudioSwitchCard(
            label = stringResource(R.string.admin_session_sound),
            checked = soundEffectsEnabled,
            onCheckedChange = { soundEffectsEnabled = it }
        )

        StudioSwitchCard(
            label = stringResource(R.string.admin_session_framing),
            checked = framingGuideEnabled,
            onCheckedChange = { framingGuideEnabled = it }
        )

        Button(
            onClick = {
                onSave(
                    countdown,
                    photosPerSession,
                    cameraFacing,
                    mirrorPreview,
                    soundEffectsEnabled,
                    framingGuideEnabled,
                    idleTimeout
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
        ) {
            Text(
                text = stringResource(R.string.admin_save_settings_button),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StepperSettingRow(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = CekrekNavy,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDecrement,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = StudioPaperBg),
                    modifier = Modifier.defaultMinSize(minWidth = 72.dp, minHeight = 72.dp)
                ) {
                    Text("-", style = MaterialTheme.typography.headlineMedium, color = CekrekNavy)
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = CekrekCoral
                )
                OutlinedButton(
                    onClick = onIncrement,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = StudioPaperBg),
                    modifier = Modifier.defaultMinSize(minWidth = 72.dp, minHeight = 72.dp)
                ) {
                    Text("+", style = MaterialTheme.typography.headlineMedium, color = CekrekNavy)
                }
            }
        }
    }
}

@Composable
private fun OutputSettingsTab(
    settings: PhotoboothSettings,
    appPackageName: String,
    appSha1Fingerprint: String?,
    pendingDriveUploads: Int,
    failedDriveUploads: Int,
    onConnectDrive: () -> android.content.Intent,
    onDriveSignInResult: (android.content.Intent?) -> Unit,
    onDisconnectDrive: () -> Unit,
    onRetryDriveUploads: () -> Unit,
    onSha1Copied: () -> Unit,
    onSave: (String, String, String, String, Boolean, Boolean, Boolean, Boolean, String, String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var saveFolder by remember(settings) { mutableStateOf(settings.saveFolder) }
    var printerName by remember(settings) { mutableStateOf(settings.printerName) }
    var thankYouText by remember(settings) { mutableStateOf(settings.thankYouText) }
    var eventFooterText by remember(settings) { mutableStateOf(settings.eventFooterText) }
    var autoPrintEnabled by remember(settings) { mutableStateOf(settings.autoPrintEnabled) }
    var saveBundleEnabled by remember(settings) { mutableStateOf(settings.saveBundleEnabled) }
    var exportMp4Enabled by remember(settings) { mutableStateOf(settings.exportMp4Enabled) }
    var driveAutoUpload by remember(settings) { mutableStateOf(settings.driveAutoUploadEnabled) }
    var driveFolderName by remember(settings) { mutableStateOf(settings.driveFolderName) }
    var driveCustomUrl by remember(settings) { mutableStateOf(settings.driveCustomUrl) }

    val driveSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onDriveSignInResult(result.data)
    }

    val isDriveConnected = settings.driveAccountEmail.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = saveFolder,
                    onValueChange = { saveFolder = it },
                    label = { Text(stringResource(R.string.admin_output_folder)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = printerName,
                    onValueChange = { printerName = it },
                    label = { Text(stringResource(R.string.admin_output_printer)) },
                    placeholder = { Text(stringResource(R.string.admin_output_printer_hint)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = thankYouText,
                    onValueChange = { thankYouText = it },
                    label = { Text(stringResource(R.string.admin_output_thank_you)) },
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = eventFooterText,
                    onValueChange = { eventFooterText = it },
                    label = { Text(stringResource(R.string.admin_output_event_footer)) },
                    placeholder = { Text(stringResource(R.string.admin_output_event_footer_hint)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        StudioSwitchCard(
            label = stringResource(R.string.admin_output_autoprint_toggle),
            checked = autoPrintEnabled,
            onCheckedChange = { autoPrintEnabled = it }
        )

        StudioSwitchCard(
            label = stringResource(R.string.admin_output_mp4_toggle),
            checked = exportMp4Enabled,
            onCheckedChange = { exportMp4Enabled = it }
        )

        // Auto-save bundle card (RAW + Template + GIF)
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.admin_output_bundle_toggle),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CekrekNavy
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.admin_output_bundle_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = saveBundleEnabled,
                    onCheckedChange = { saveBundleEnabled = it },
                    colors = studioSwitchColors()
                )
            }
        }

        // Google Drive Auto-Upload Card
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                color = if (isDriveConnected) SuccessGreen.copy(alpha = 0.12f) else StudioSoftSurface,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDriveConnected) {
                                Icons.Rounded.CloudDone
                            } else {
                                Icons.Rounded.CloudOff
                            },
                            contentDescription = null,
                            tint = if (isDriveConnected) SuccessGreen else MutedSlate,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.admin_drive_section_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = CekrekNavy
                        )
                        Text(
                            text = if (isDriveConnected) {
                                stringResource(
                                    R.string.admin_drive_account_connected,
                                    settings.driveAccountEmail
                                )
                            } else {
                                stringResource(R.string.admin_drive_account_disconnected)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDriveConnected) SuccessGreen else MutedSlate
                        )
                    }
                }

                if (isDriveConnected) {
                    OutlinedButton(
                        onClick = onDisconnectDrive,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_drive_disconnect_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ErrorCoral,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Button(
                        onClick = { driveSignInLauncher.launch(onConnectDrive()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CekrekNavy,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.admin_drive_connect_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (appPackageName.isNotBlank() && !appSha1Fingerprint.isNullOrBlank()) {
                        Surface(
                            color = StudioPaperBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_drive_setup_title),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = CekrekNavy
                                )
                                Text(
                                    text = stringResource(R.string.admin_drive_setup_package, appPackageName),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MutedSlate
                                )
                                Text(
                                    text = stringResource(R.string.admin_drive_setup_sha1, appSha1Fingerprint),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = MutedSlate
                                )
                                OutlinedButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(appSha1Fingerprint))
                                        onSha1Copied()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 72.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = CekrekNavy,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.admin_drive_copy_sha1),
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
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.admin_drive_auto_upload_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = CekrekNavy,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = driveAutoUpload,
                        onCheckedChange = { driveAutoUpload = it },
                        colors = studioSwitchColors()
                    )
                }

                OutlinedTextField(
                    value = driveFolderName,
                    onValueChange = { driveFolderName = it },
                    label = { Text(stringResource(R.string.admin_drive_folder_label)) },
                    placeholder = { Text(stringResource(R.string.admin_drive_folder_hint)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = driveCustomUrl,
                    onValueChange = { driveCustomUrl = it },
                    label = { Text(stringResource(R.string.admin_drive_custom_url_label)) },
                    placeholder = { Text(stringResource(R.string.admin_drive_custom_url_hint)) },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.admin_drive_custom_url_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSlate
                )
                if (settings.driveCustomUrl.isBlank() && settings.driveFolderWebLink.isNotBlank()) {
                    Text(
                        text = stringResource(
                            R.string.admin_drive_resolved_folder_url,
                            settings.driveFolderWebLink
                        ),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SuccessGreen
                    )
                }

                Text(
                    text = stringResource(
                        R.string.admin_drive_queue_status,
                        pendingDriveUploads,
                        failedDriveUploads
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (failedDriveUploads > 0) ErrorCoral else MutedSlate
                )

                if (pendingDriveUploads > 0 || failedDriveUploads > 0) {
                    OutlinedButton(
                        onClick = onRetryDriveUploads,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 72.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.admin_drive_retry_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CekrekCoral,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                onSave(
                    saveFolder,
                    printerName,
                    thankYouText,
                    eventFooterText,
                    autoPrintEnabled,
                    saveBundleEnabled,
                    exportMp4Enabled,
                    driveAutoUpload,
                    driveFolderName,
                    driveCustomUrl
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
        ) {
            Text(
                text = stringResource(R.string.admin_save_settings_button),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StatsTab(stats: SessionStats) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        label = stringResource(R.string.admin_stats_sessions),
                        value = stats.totalSessions,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = stringResource(R.string.admin_stats_photos),
                        value = stats.totalPhotos,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        label = stringResource(R.string.admin_stats_prints),
                        value = stats.totalPrints,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = stringResource(R.string.admin_stats_shares),
                        value = stats.totalShares,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                StatCard(
                    label = stringResource(R.string.admin_stats_sessions),
                    value = stats.totalSessions
                )
                StatCard(
                    label = stringResource(R.string.admin_stats_photos),
                    value = stats.totalPhotos
                )
                StatCard(
                    label = stringResource(R.string.admin_stats_prints),
                    value = stats.totalPrints
                )
                StatCard(
                    label = stringResource(R.string.admin_stats_shares),
                    value = stats.totalShares
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, StudioBorder),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = CekrekNavy
            )
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = CekrekCoral
            )
        }
    }
}

@Composable
private fun SecuritySettingsTab(
    settings: PhotoboothSettings,
    onToggleKioskMode: (Boolean) -> Unit,
    onSaveAccessRules: (Boolean, String, Int) -> Unit,
    onChangePin: (String, String, String) -> Unit
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var voucherEnabled by remember(settings) { mutableStateOf(settings.sessionVoucherEnabled) }
    var voucherCode by remember(settings) { mutableStateOf(settings.sessionVoucherCode) }
    var maxDailyText by remember(settings) { mutableStateOf(settings.maxDailySessions.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.admin_security_kiosk_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = CekrekNavy
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.admin_security_kiosk_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSlate
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = settings.kioskModeEnabled,
                    onCheckedChange = onToggleKioskMode,
                    colors = studioSwitchColors()
                )
            }
        }

        // Voucher & Daily Session Quota Card
        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_access_section_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = CekrekNavy
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.admin_access_voucher_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = CekrekNavy,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = voucherEnabled,
                        onCheckedChange = { voucherEnabled = it },
                        colors = studioSwitchColors()
                    )
                }
                OutlinedTextField(
                    value = voucherCode,
                    onValueChange = { voucherCode = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.admin_access_voucher_code)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxDailyText,
                    onValueChange = { maxDailyText = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.admin_access_daily_quota)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveAccessRules(
                            voucherEnabled,
                            voucherCode,
                            maxDailyText.toIntOrNull() ?: 0
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CekrekNavy,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 72.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_access_save_button),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }

        Surface(
            color = StudioCardSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_security_default_pin_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlate
                )

                OutlinedTextField(
                    value = oldPin,
                    onValueChange = { oldPin = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.admin_security_old_pin)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.admin_security_new_pin)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.admin_security_confirm_pin)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Button(
            onClick = {
                onChangePin(oldPin, newPin, confirmPin)
                oldPin = ""
                newPin = ""
                confirmPin = ""
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = CekrekCoral,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
        ) {
            Text(
                text = stringResource(R.string.admin_security_change_pin_button),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StudioSwitchCard(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = CekrekNavy,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = studioSwitchColors()
            )
        }
    }
}

@Composable
private fun StudioChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = if (selected) null else BorderStroke(1.dp, StudioBorder),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) CekrekNavy else StudioPaperBg,
            contentColor = if (selected) Color.White else CekrekNavy
        ),
        modifier = modifier.defaultMinSize(minHeight = 72.dp)
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun studioSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = CekrekCoral,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = StudioBorder
)

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CekrekNavy,
    unfocusedBorderColor = StudioBorder,
    focusedLabelColor = CekrekNavy,
    unfocusedLabelColor = MutedSlate,
    focusedTextColor = CekrekNavy,
    unfocusedTextColor = CekrekNavy,
    cursorColor = CekrekCoral
)
