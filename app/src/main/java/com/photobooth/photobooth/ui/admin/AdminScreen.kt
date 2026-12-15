package com.photobooth.photobooth.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.ui.theme.CekrekCoral
import com.photobooth.photobooth.ui.theme.CekrekNavy
import com.photobooth.photobooth.ui.theme.ErrorCoral
import com.photobooth.photobooth.ui.theme.MutedSlate
import com.photobooth.photobooth.ui.theme.StudioBorder
import com.photobooth.photobooth.ui.theme.StudioCardSurface
import com.photobooth.photobooth.ui.theme.StudioPaperBg
import com.photobooth.photobooth.ui.theme.StudioSoftSurface
import com.photobooth.photobooth.ui.theme.SuccessGreen

@Composable
fun AdminScreen(
    viewModel: AdminViewModel,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPaperBg)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.admin_title),
                    style = MaterialTheme.typography.headlineLarge,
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
                        style = MaterialTheme.typography.bodyMedium.copy(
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
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, StudioBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = StudioCardSurface,
                    contentColor = CekrekNavy
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.defaultMinSize(minHeight = 72.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                    contentDescription = null,
                    tint = CekrekNavy,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.admin_exit_button),
                    style = MaterialTheme.typography.titleMedium.copy(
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
                    onImportTemplate = viewModel::importTemplate,
                    onEditTemplate = viewModel::openSlotEditor,
                    onDeleteTemplate = viewModel::deleteTemplate
                )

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
                    kioskModeEnabled = uiState.settings.kioskModeEnabled,
                    onToggleKioskMode = viewModel::setKioskMode,
                    onChangePin = viewModel::changeAdminPin
                )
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
}

@Composable
private fun AdminTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (selected) 2.dp else 0.dp,
            pressedElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) CekrekNavy else Color.Transparent,
            contentColor = if (selected) Color.White else MutedSlate
        ),
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = modifier.defaultMinSize(minHeight = 72.dp)
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun TemplatesTab(
    templates: List<Template>,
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

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(templates, key = { it.id }) { template ->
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
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(86.dp)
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
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.SemiBold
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
                            Text(
                                text = "$badge • $slotCount • ${template.canvasWidth}×${template.canvasHeight}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSlate
                            )
                        }

                        if (!template.isBundled) {
                            OutlinedButton(
                                onClick = { onEditTemplate(template) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = CekrekNavy,
                                    modifier = Modifier.size(20.dp)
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
                                onClick = { onDeleteTemplate(template) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.35f)),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 72.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.admin_template_delete_button),
                                    tint = ErrorCoral
                                )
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
    onSave: (Int, Int, CameraFacing, Boolean, Int) -> Unit
) {
    var countdown by remember(settings) { mutableIntStateOf(settings.countdownSeconds) }
    var photosPerSession by remember(settings) { mutableIntStateOf(settings.photosPerSession) }
    var cameraFacing by remember(settings) { mutableStateOf(settings.cameraFacing) }
    var mirrorPreview by remember(settings) { mutableStateOf(settings.mirrorPreview) }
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
                    text = stringResource(R.string.admin_session_mirror),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = CekrekNavy
                )
                Switch(
                    checked = mirrorPreview,
                    onCheckedChange = { mirrorPreview = it },
                    colors = studioSwitchColors()
                )
            }
        }

        Button(
            onClick = {
                onSave(countdown, photosPerSession, cameraFacing, mirrorPreview, idleTimeout)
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
    onSave: (String, String, String, Boolean, Boolean, String) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var saveFolder by remember(settings) { mutableStateOf(settings.saveFolder) }
    var printerName by remember(settings) { mutableStateOf(settings.printerName) }
    var thankYouText by remember(settings) { mutableStateOf(settings.thankYouText) }
    var saveBundleEnabled by remember(settings) { mutableStateOf(settings.saveBundleEnabled) }
    var driveAutoUpload by remember(settings) { mutableStateOf(settings.driveAutoUploadEnabled) }
    var driveFolderName by remember(settings) { mutableStateOf(settings.driveFolderName) }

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
            }
        }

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
                    saveBundleEnabled,
                    driveAutoUpload,
                    driveFolderName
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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

@Composable
private fun StatCard(
    label: String,
    value: Int
) {
    Surface(
        color = StudioCardSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, StudioBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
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
    kioskModeEnabled: Boolean,
    onToggleKioskMode: (Boolean) -> Unit,
    onChangePin: (String, String, String) -> Unit
) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }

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
                    checked = kioskModeEnabled,
                    onCheckedChange = onToggleKioskMode,
                    colors = studioSwitchColors()
                )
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
