package com.photobooth.photobooth.ui.admin

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.api.CommonStatusCodes
import com.photobooth.photobooth.R
import com.photobooth.photobooth.data.drive.DriveSignInException
import com.photobooth.photobooth.data.drive.GoogleDriveAuthManager
import com.photobooth.photobooth.data.repository.LutRepository
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.data.repository.SessionStats
import com.photobooth.photobooth.data.repository.StickerRepository
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.data.settings.CameraFacing
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.LutFilter
import com.photobooth.photobooth.domain.model.Session
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.StickerOption
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.domain.model.UploadStatus
import com.photobooth.photobooth.domain.usecase.EnqueueDriveUploadUseCase
import com.photobooth.photobooth.print.PhotoboothPrintHelper
import com.photobooth.photobooth.ui.result.QrDialogState
import com.photobooth.photobooth.util.PinHasher
import com.photobooth.photobooth.util.QrCodeGenerator
import com.photobooth.photobooth.util.QrDownloadServer
import com.photobooth.photobooth.util.SessionStorageHelper
import com.photobooth.photobooth.util.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AdminTab {
    TEMPLATES,
    LUTS,
    GALLERY,
    SESSION,
    OUTPUT,
    STATS,
    SECURITY
}

data class AdminUiState(
    val selectedTab: AdminTab = AdminTab.TEMPLATES,
    val templates: List<Template> = emptyList(),
    val luts: List<LutFilter> = emptyList(),
    val customStickers: List<StickerOption> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val galleryQrState: QrDialogState? = null,
    val editingTemplate: Template? = null,
    val settings: PhotoboothSettings = PhotoboothSettings(),
    val stats: SessionStats = SessionStats(),
    val pendingDriveUploads: Int = 0,
    val failedDriveUploads: Int = 0,
    val availableMegabytes: Long = Long.MAX_VALUE,
    val isStorageLow: Boolean = false,
    val appPackageName: String = "",
    val appSha1Fingerprint: String? = null,
    @StringRes val feedbackMessageRes: Int? = null,
    val feedbackFormatArg: String? = null,
    val isFeedbackError: Boolean = false
)

class AdminViewModel(
    private val appContext: Context,
    private val templateRepository: TemplateRepository,
    private val lutRepository: LutRepository,
    private val stickerRepository: StickerRepository,
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val driveAuthManager: GoogleDriveAuthManager,
    private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
    private val printHelper: PhotoboothPrintHelper,
    private val sessionStorageHelper: SessionStorageHelper,
    private val storageHelper: StorageHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    private val qrDownloadServer = QrDownloadServer()

    init {
        refreshStorage()
        refreshTemplates()
        refreshLuts()
        refreshCustomStickers()
        _uiState.update {
            it.copy(
                appPackageName = driveAuthManager.getAppPackageName(),
                appSha1Fingerprint = driveAuthManager.getSigningSha1Fingerprint()
            )
        }
        viewModelScope.launch {
            val activeEmail = driveAuthManager.getConnectedEmail()
            settingsRepository.settings.collect { settings ->
                if (activeEmail != null && settings.driveAccountEmail.isBlank()) {
                    settingsRepository.updateDriveAccountEmail(activeEmail)
                }
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            sessionRepository.observeStats().collect { stats ->
                _uiState.update { it.copy(stats = stats) }
            }
        }
        viewModelScope.launch {
            sessionRepository.observeSessions().collect { sessions ->
                _uiState.update {
                    it.copy(
                        sessions = sessions,
                        pendingDriveUploads = sessions.count { s ->
                            s.uploadStatus == UploadStatus.PENDING
                        },
                        failedDriveUploads = sessions.count { s ->
                            s.uploadStatus == UploadStatus.FAILED
                        }
                    )
                }
            }
        }
    }

    private fun setFeedback(
        @StringRes res: Int?,
        isError: Boolean = false,
        formatArg: String? = null
    ) {
        _uiState.update {
            it.copy(
                feedbackMessageRes = res,
                feedbackFormatArg = formatArg,
                isFeedbackError = isError
            )
        }
    }

    fun selectTab(tab: AdminTab) {
        _uiState.update {
            it.copy(
                selectedTab = tab,
                feedbackMessageRes = null,
                feedbackFormatArg = null,
                isFeedbackError = false
            )
        }
        refreshStorage()
    }

    fun showSha1CopiedFeedback() {
        setFeedback(R.string.admin_drive_sha1_copied)
    }

    fun refreshTemplates() {
        viewModelScope.launch {
            val loaded = templateRepository.loadAllTemplates()
            _uiState.update { it.copy(templates = loaded) }
        }
    }

    fun refreshLuts() {
        viewModelScope.launch {
            val loaded = lutRepository.loadAllLuts()
            _uiState.update { it.copy(luts = loaded) }
        }
    }

    fun refreshCustomStickers() {
        viewModelScope.launch {
            val loaded = stickerRepository.loadCustomStickers()
            _uiState.update { it.copy(customStickers = loaded) }
        }
    }

    fun importLut(name: String, uri: Uri) {
        viewModelScope.launch {
            lutRepository.importLut(name, uri).fold(
                onSuccess = {
                    refreshLuts()
                    refreshStorage()
                    setFeedback(R.string.admin_lut_import_success)
                },
                onFailure = {
                    setFeedback(R.string.admin_lut_import_error, isError = true)
                }
            )
        }
    }

    fun toggleLockLut(lutId: String) {
        viewModelScope.launch {
            val currentlyLocked = _uiState.value.settings.lockedLutId == lutId
            val nextId = if (currentlyLocked) "" else lutId
            settingsRepository.updateLockedLutId(nextId)
            setFeedback(
                if (nextId.isNotEmpty()) R.string.admin_lut_locked_msg else R.string.admin_lut_unlocked_msg
            )
        }
    }

    fun deleteLut(lut: LutFilter) {
        viewModelScope.launch {
            if (_uiState.value.settings.lockedLutId == lut.id) {
                settingsRepository.updateLockedLutId("")
            }
            lutRepository.deleteLut(lut).onSuccess {
                refreshLuts()
                refreshStorage()
                setFeedback(R.string.admin_lut_delete_success)
            }
        }
    }

    fun importCustomSticker(label: String, uri: Uri) {
        viewModelScope.launch {
            stickerRepository.importCustomSticker(label, uri).fold(
                onSuccess = {
                    refreshCustomStickers()
                    refreshStorage()
                    setFeedback(R.string.admin_sticker_import_success)
                },
                onFailure = {
                    setFeedback(R.string.admin_sticker_import_error, isError = true)
                }
            )
        }
    }

    fun deleteCustomSticker(option: StickerOption) {
        viewModelScope.launch {
            stickerRepository.deleteCustomSticker(option).onSuccess {
                refreshCustomStickers()
                refreshStorage()
                setFeedback(R.string.admin_sticker_delete_success)
            }
        }
    }

    fun importHomeBanner(uri: Uri) {
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Failed to read banner image")
                    sessionStorageHelper.saveHomeBannerFile(bytes)
                }.getOrNull()
            }
            if (savedFile != null) {
                settingsRepository.updateHomeBannerPath(savedFile.absolutePath)
                setFeedback(R.string.admin_banner_updated_msg)
            } else {
                setFeedback(R.string.admin_template_import_error, isError = true)
            }
        }
    }

    fun resetHomeBanner() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { sessionStorageHelper.clearHomeBannerFile() }
            settingsRepository.updateHomeBannerPath("")
            setFeedback(R.string.admin_banner_reset_msg)
        }
    }

    fun reprintSession(session: Session) {
        viewModelScope.launch {
            val printerHint = _uiState.value.settings.printerName
            val res = printHelper.printPhoto(File(session.resultPath), printerHint)
            res.fold(
                onSuccess = {
                    sessionRepository.markPrinted(session.id)
                    setFeedback(R.string.result_print_started)
                },
                onFailure = {
                    setFeedback(R.string.admin_gallery_print_error, isError = true)
                }
            )
        }
    }

    fun openSessionQr(session: Session, pageTitle: String, downloadLabel: String) {
        _uiState.update { it.copy(galleryQrState = QrDialogState.Loading) }
        viewModelScope.launch {
            val driveLink = _uiState.value.settings.resolvePreferredDriveUrl(session.driveWebLink)
            if (driveLink != null) {
                val bmp = QrCodeGenerator.generateQrBitmap(driveLink, sizePx = 512)
                _uiState.update {
                    it.copy(
                        galleryQrState = QrDialogState.Ready(
                            qrBitmap = bmp,
                            url = driveLink,
                            isGoogleDriveLink = true
                        )
                    )
                }
                return@launch
            }

            val file = File(session.resultPath)
            if (!file.exists()) {
                _uiState.update { it.copy(galleryQrState = null) }
                setFeedback(R.string.template_error_message, isError = true)
                return@launch
            }

            val localUrl = qrDownloadServer.start(
                file = file,
                scope = viewModelScope,
                pageTitle = pageTitle,
                downloadButtonLabel = downloadLabel
            )
            if (localUrl == null) {
                _uiState.update { it.copy(galleryQrState = QrDialogState.NoNetwork) }
            } else {
                val bmp = QrCodeGenerator.generateQrBitmap(localUrl, sizePx = 512)
                _uiState.update {
                    it.copy(
                        galleryQrState = QrDialogState.Ready(
                            qrBitmap = bmp,
                            url = localUrl,
                            isGoogleDriveLink = false
                        )
                    )
                }
            }
        }
    }

    fun closeSessionQr() {
        qrDownloadServer.stop()
        _uiState.update { it.copy(galleryQrState = null) }
    }

    private fun refreshStorage() {
        _uiState.update {
            it.copy(
                availableMegabytes = storageHelper.getAvailableMegabytes(),
                isStorageLow = storageHelper.isStorageCriticallyLow()
            )
        }
    }

    fun importTemplate(name: String, pngUri: Uri) {
        viewModelScope.launch {
            val result = templateRepository.importPngTemplate(name, pngUri)
            result.fold(
                onSuccess = { imported ->
                    refreshTemplates()
                    refreshStorage()
                    _uiState.update {
                        it.copy(
                            editingTemplate = imported,
                            feedbackMessageRes = R.string.admin_template_import_success,
                            feedbackFormatArg = null,
                            isFeedbackError = false
                        )
                    }
                },
                onFailure = {
                    setFeedback(R.string.admin_template_import_error, isError = true)
                }
            )
        }
    }

    fun openSlotEditor(template: Template) {
        _uiState.update { it.copy(editingTemplate = template, feedbackMessageRes = null, feedbackFormatArg = null) }
    }

    fun closeSlotEditor() {
        _uiState.update { it.copy(editingTemplate = null) }
    }

    fun saveEditedTemplate(
        template: Template,
        name: String,
        orientation: TemplateOrientation,
        slots: List<TemplateSlot>
    ) {
        viewModelScope.launch {
            val result = templateRepository.updateImportedTemplate(
                template = template,
                newName = name,
                newOrientation = orientation,
                newSlots = slots
            )
            result.fold(
                onSuccess = {
                    refreshTemplates()
                    _uiState.update {
                        it.copy(
                            editingTemplate = null,
                            feedbackMessageRes = R.string.admin_slot_saved,
                            feedbackFormatArg = null,
                            isFeedbackError = false
                        )
                    }
                },
                onFailure = {
                    setFeedback(R.string.admin_slot_invalid, isError = true)
                }
            )
        }
    }

    fun deleteTemplate(template: Template) {
        viewModelScope.launch {
            templateRepository.deleteImportedTemplate(template).onSuccess {
                settingsRepository.setTemplateEnabled(template.id, true)
                refreshTemplates()
                refreshStorage()
                setFeedback(R.string.admin_template_delete_success)
            }
        }
    }

    fun setShowBundledTemplates(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateShowBundledTemplates(enabled)
            setFeedback(
                if (enabled) {
                    R.string.admin_template_bundled_shown_msg
                } else {
                    R.string.admin_template_bundled_hidden_msg
                }
            )
        }
    }

    fun toggleTemplateEnabled(template: Template, enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTemplateEnabled(template.id, enabled)
            setFeedback(
                res = if (enabled) {
                    R.string.admin_template_enabled_msg
                } else {
                    R.string.admin_template_disabled_msg
                },
                formatArg = template.name
            )
        }
    }

    fun saveSessionSettings(
        countdownSeconds: Int,
        photosPerSession: Int,
        cameraFacing: CameraFacing,
        mirrorPreview: Boolean,
        soundEffectsEnabled: Boolean,
        framingGuideEnabled: Boolean,
        idleTimeoutSeconds: Int
    ) {
        viewModelScope.launch {
            settingsRepository.updateSessionSettings(
                countdownSeconds = countdownSeconds,
                photosPerSession = photosPerSession,
                cameraFacing = cameraFacing,
                mirrorPreview = mirrorPreview,
                soundEffectsEnabled = soundEffectsEnabled,
                framingGuideEnabled = framingGuideEnabled,
                idleTimeoutSeconds = idleTimeoutSeconds
            )
            setFeedback(R.string.admin_settings_saved)
        }
    }

    fun saveOutputSettings(
        saveFolder: String,
        printerName: String,
        thankYouText: String,
        eventFooterText: String,
        autoPrintEnabled: Boolean,
        saveBundleEnabled: Boolean,
        exportMp4Enabled: Boolean,
        driveAutoUploadEnabled: Boolean,
        driveFolderName: String,
        driveCustomUrl: String
    ) {
        viewModelScope.launch {
            settingsRepository.updateOutputSettings(
                saveFolder = saveFolder,
                printerName = printerName,
                thankYouText = thankYouText,
                eventFooterText = eventFooterText,
                autoPrintEnabled = autoPrintEnabled,
                saveBundleEnabled = saveBundleEnabled,
                exportMp4Enabled = exportMp4Enabled
            )
            val canEnableDrive =
                driveAutoUploadEnabled && _uiState.value.settings.driveAccountEmail.isNotBlank()
            settingsRepository.updateDriveSettings(
                autoUploadEnabled = canEnableDrive,
                folderName = driveFolderName,
                customUrl = driveCustomUrl
            )
            if (driveAutoUploadEnabled && !canEnableDrive) {
                setFeedback(R.string.admin_drive_connect_first_warning, isError = true)
            } else {
                setFeedback(R.string.admin_settings_saved)
            }
        }
    }

    fun buildDriveSignInIntent(): Intent = driveAuthManager.buildSignInIntent()

    fun handleDriveSignInResult(data: Intent?) {
        viewModelScope.launch {
            driveAuthManager.handleSignInResult(data).fold(
                onSuccess = { email ->
                    settingsRepository.updateDriveAccountEmail(email)
                    setFeedback(R.string.admin_drive_connected_msg)
                },
                onFailure = { error ->
                    val signInError = error as? DriveSignInException
                    val statusCode = signInError?.statusCode
                    val (msgRes, arg) = when {
                        signInError?.scopeMissing == true ->
                            R.string.admin_drive_auth_scope_denied to null
                        statusCode == 12501 || statusCode == CommonStatusCodes.CANCELED ->
                            R.string.admin_drive_auth_cancelled to null
                        statusCode == CommonStatusCodes.NETWORK_ERROR ->
                            R.string.admin_drive_auth_network to null
                        statusCode != null ->
                            R.string.admin_drive_auth_failed_code to statusCode.toString()
                        else ->
                            R.string.admin_drive_auth_failed to null
                    }
                    setFeedback(msgRes, isError = true, formatArg = arg)
                }
            )
        }
    }

    fun disconnectDriveAccount() {
        viewModelScope.launch {
            driveAuthManager.signOut()
            settingsRepository.updateDriveAccountEmail("")
            setFeedback(R.string.admin_drive_disconnected_msg)
        }
    }

    fun retryDriveUploads() {
        if (_uiState.value.settings.driveAccountEmail.isBlank()) {
            setFeedback(R.string.admin_drive_connect_first_warning, isError = true)
            return
        }
        enqueueDriveUploadUseCase(forceManualRetry = true)
        setFeedback(R.string.admin_drive_retry_started)
    }

    fun setKioskMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateKioskMode(enabled)
            setFeedback(
                if (enabled) R.string.admin_kiosk_enabled_msg else R.string.admin_kiosk_disabled_msg
            )
        }
    }

    fun saveEventAccessSettings(
        voucherEnabled: Boolean,
        voucherCode: String,
        maxDailySessions: Int
    ) {
        viewModelScope.launch {
            settingsRepository.updateEventAccessSettings(
                voucherEnabled = voucherEnabled,
                voucherCode = voucherCode,
                maxDailySessions = maxDailySessions
            )
            setFeedback(R.string.admin_settings_saved)
        }
    }

    fun changeAdminPin(
        oldPin: String,
        newPin: String,
        confirmPin: String
    ) {
        val currentHash = _uiState.value.settings.adminPinHash
        when {
            !PinHasher.verify(oldPin, currentHash) -> {
                setFeedback(R.string.admin_security_wrong_old_pin, isError = true)
            }

            newPin.length != 4 || !newPin.all { it.isDigit() } -> {
                setFeedback(R.string.admin_security_invalid_new_pin, isError = true)
            }

            newPin != confirmPin -> {
                setFeedback(R.string.admin_security_pin_mismatch, isError = true)
            }

            else -> {
                viewModelScope.launch {
                    settingsRepository.updateAdminPin(newPin)
                    setFeedback(R.string.admin_security_pin_changed)
                }
            }
        }
    }

    override fun onCleared() {
        qrDownloadServer.stop()
        super.onCleared()
    }

    class Factory(
        private val appContext: Context,
        private val templateRepository: TemplateRepository,
        private val lutRepository: LutRepository,
        private val stickerRepository: StickerRepository,
        private val settingsRepository: SettingsRepository,
        private val sessionRepository: SessionRepository,
        private val driveAuthManager: GoogleDriveAuthManager,
        private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
        private val printHelper: PhotoboothPrintHelper,
        private val sessionStorageHelper: SessionStorageHelper,
        private val storageHelper: StorageHelper
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminViewModel(
                appContext = appContext,
                templateRepository = templateRepository,
                lutRepository = lutRepository,
                stickerRepository = stickerRepository,
                settingsRepository = settingsRepository,
                sessionRepository = sessionRepository,
                driveAuthManager = driveAuthManager,
                enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                printHelper = printHelper,
                sessionStorageHelper = sessionStorageHelper,
                storageHelper = storageHelper
            ) as T
        }
    }
}
