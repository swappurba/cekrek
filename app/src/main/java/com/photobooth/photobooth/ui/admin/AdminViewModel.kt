package com.photobooth.photobooth.ui.admin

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
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.data.repository.SessionStats
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.data.settings.CameraFacing
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.model.TemplateOrientation
import com.photobooth.photobooth.domain.model.TemplateSlot
import com.photobooth.photobooth.domain.model.UploadStatus
import com.photobooth.photobooth.domain.usecase.EnqueueDriveUploadUseCase
import com.photobooth.photobooth.util.PinHasher
import com.photobooth.photobooth.util.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTab {
    TEMPLATES,
    SESSION,
    OUTPUT,
    STATS,
    SECURITY
}

data class AdminUiState(
    val selectedTab: AdminTab = AdminTab.TEMPLATES,
    val templates: List<Template> = emptyList(),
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
    private val templateRepository: TemplateRepository,
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val driveAuthManager: GoogleDriveAuthManager,
    private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
    private val storageHelper: StorageHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        refreshStorage()
        refreshTemplates()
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
                            isFeedbackError = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            feedbackMessageRes = R.string.admin_template_import_error,
                            isFeedbackError = true
                        )
                    }
                }
            )
        }
    }

    fun openSlotEditor(template: Template) {
        _uiState.update { it.copy(editingTemplate = template, feedbackMessageRes = null) }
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
                            isFeedbackError = false
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            feedbackMessageRes = R.string.admin_slot_invalid,
                            isFeedbackError = true
                        )
                    }
                }
            )
        }
    }

    fun deleteTemplate(template: Template) {
        viewModelScope.launch {
            templateRepository.deleteImportedTemplate(template).onSuccess {
                refreshTemplates()
                refreshStorage()
                _uiState.update {
                    it.copy(
                        feedbackMessageRes = R.string.admin_template_delete_success,
                        isFeedbackError = false
                    )
                }
            }
        }
    }

    fun saveSessionSettings(
        countdownSeconds: Int,
        photosPerSession: Int,
        cameraFacing: CameraFacing,
        mirrorPreview: Boolean,
        idleTimeoutSeconds: Int
    ) {
        viewModelScope.launch {
            settingsRepository.updateSessionSettings(
                countdownSeconds = countdownSeconds,
                photosPerSession = photosPerSession,
                cameraFacing = cameraFacing,
                mirrorPreview = mirrorPreview,
                idleTimeoutSeconds = idleTimeoutSeconds
            )
            _uiState.update {
                it.copy(
                    feedbackMessageRes = R.string.admin_settings_saved,
                    isFeedbackError = false
                )
            }
        }
    }

    fun saveOutputSettings(
        saveFolder: String,
        printerName: String,
        thankYouText: String,
        saveBundleEnabled: Boolean,
        driveAutoUploadEnabled: Boolean,
        driveFolderName: String
    ) {
        viewModelScope.launch {
            settingsRepository.updateOutputSettings(
                saveFolder = saveFolder,
                printerName = printerName,
                thankYouText = thankYouText,
                saveBundleEnabled = saveBundleEnabled
            )
            val canEnableDrive =
                driveAutoUploadEnabled && _uiState.value.settings.driveAccountEmail.isNotBlank()
            settingsRepository.updateDriveSettings(
                autoUploadEnabled = canEnableDrive,
                folderName = driveFolderName
            )
            _uiState.update {
                if (driveAutoUploadEnabled && !canEnableDrive) {
                    it.copy(
                        feedbackMessageRes = R.string.admin_drive_connect_first_warning,
                        feedbackFormatArg = null,
                        isFeedbackError = true
                    )
                } else {
                    it.copy(
                        feedbackMessageRes = R.string.admin_settings_saved,
                        feedbackFormatArg = null,
                        isFeedbackError = false
                    )
                }
            }
        }
    }

    fun buildDriveSignInIntent(): Intent = driveAuthManager.buildSignInIntent()

    fun handleDriveSignInResult(data: Intent?) {
        viewModelScope.launch {
            driveAuthManager.handleSignInResult(data).fold(
                onSuccess = { email ->
                    settingsRepository.updateDriveAccountEmail(email)
                    _uiState.update {
                        it.copy(
                            feedbackMessageRes = R.string.admin_drive_connected_msg,
                            feedbackFormatArg = null,
                            isFeedbackError = false
                        )
                    }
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
                    _uiState.update {
                        it.copy(
                            feedbackMessageRes = msgRes,
                            feedbackFormatArg = arg,
                            isFeedbackError = true
                        )
                    }
                }
            )
        }
    }

    fun disconnectDriveAccount() {
        viewModelScope.launch {
            driveAuthManager.signOut()
            settingsRepository.updateDriveAccountEmail("")
            _uiState.update {
                it.copy(
                    feedbackMessageRes = R.string.admin_drive_disconnected_msg,
                    isFeedbackError = false
                )
            }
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
            _uiState.update {
                it.copy(
                    feedbackMessageRes = if (enabled) {
                        R.string.admin_kiosk_enabled_msg
                    } else {
                        R.string.admin_kiosk_disabled_msg
                    },
                    isFeedbackError = false
                )
            }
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

    class Factory(
        private val templateRepository: TemplateRepository,
        private val settingsRepository: SettingsRepository,
        private val sessionRepository: SessionRepository,
        private val driveAuthManager: GoogleDriveAuthManager,
        private val enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
        private val storageHelper: StorageHelper
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AdminViewModel(
                templateRepository = templateRepository,
                settingsRepository = settingsRepository,
                sessionRepository = sessionRepository,
                driveAuthManager = driveAuthManager,
                enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                storageHelper = storageHelper
            ) as T
        }
    }
}
