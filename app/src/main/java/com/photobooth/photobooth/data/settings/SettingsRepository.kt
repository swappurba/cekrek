package com.photobooth.photobooth.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.util.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "photobooth_settings"
)

enum class CameraFacing {
    FRONT,
    BACK,
    EXTERNAL
}

data class PhotoboothSettings(
    val countdownSeconds: Int = 3,
    val photosPerSession: Int = 3,
    val cameraFacing: CameraFacing = CameraFacing.FRONT,
    val mirrorPreview: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val framingGuideEnabled: Boolean = true,
    val saveFolder: String = DEFAULT_SAVE_FOLDER,
    val printerName: String = "",
    val thankYouText: String = "",
    val eventFooterText: String = "",
    val autoPrintEnabled: Boolean = false,
    val lockedLutId: String = "",
    val exportMp4Enabled: Boolean = true,
    val homeBannerPath: String = "",
    val adminPinHash: String = PinHasher.hash(PinHasher.DEFAULT_ADMIN_PIN),
    val idleTimeoutSeconds: Int = 30,
    val kioskModeEnabled: Boolean = false,
    val sessionVoucherEnabled: Boolean = false,
    val sessionVoucherCode: String = DEFAULT_VOUCHER_CODE,
    val maxDailySessions: Int = 0,
    val saveBundleEnabled: Boolean = true,
    val driveAutoUploadEnabled: Boolean = false,
    val driveFolderName: String = DEFAULT_DRIVE_FOLDER,
    val driveCustomUrl: String = "",
    val driveFolderWebLink: String = "",
    val driveAccountEmail: String = "",
    val showBundledTemplates: Boolean = true,
    val disabledTemplateIds: Set<String> = emptySet()
) {
    fun isTemplateEnabled(template: Template): Boolean {
        if (template.isBundled && !showBundledTemplates) return false
        return template.id !in disabledTemplateIds
    }

    fun resolvePreferredDriveUrl(sessionDriveWebLink: String? = null): String? {
        return driveCustomUrl.trim().takeIf { it.isNotBlank() }
            ?: sessionDriveWebLink?.trim()?.takeIf { it.isNotBlank() }
            ?: driveFolderWebLink.trim().takeIf { it.isNotBlank() }
    }

    companion object {
        const val DEFAULT_SAVE_FOLDER = "Photobooth"
        const val DEFAULT_DRIVE_FOLDER = "Photobooth"
        const val DEFAULT_VOUCHER_CODE = "8888"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val COUNTDOWN_SECONDS = intPreferencesKey("countdown_seconds")
        val PHOTOS_PER_SESSION = intPreferencesKey("photos_per_session")
        val CAMERA_FACING = stringPreferencesKey("camera_facing")
        val MIRROR_PREVIEW = booleanPreferencesKey("mirror_preview")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val FRAMING_GUIDE_ENABLED = booleanPreferencesKey("framing_guide_enabled")
        val SAVE_FOLDER = stringPreferencesKey("save_folder")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val THANK_YOU_TEXT = stringPreferencesKey("thank_you_text")
        val EVENT_FOOTER_TEXT = stringPreferencesKey("event_footer_text")
        val AUTO_PRINT_ENABLED = booleanPreferencesKey("auto_print_enabled")
        val LOCKED_LUT_ID = stringPreferencesKey("locked_lut_id")
        val EXPORT_MP4_ENABLED = booleanPreferencesKey("export_mp4_enabled")
        val HOME_BANNER_PATH = stringPreferencesKey("home_banner_path")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val IDLE_TIMEOUT_SECONDS = intPreferencesKey("idle_timeout_seconds")
        val KIOSK_MODE_ENABLED = booleanPreferencesKey("kiosk_mode_enabled")
        val SESSION_VOUCHER_ENABLED = booleanPreferencesKey("session_voucher_enabled")
        val SESSION_VOUCHER_CODE = stringPreferencesKey("session_voucher_code")
        val MAX_DAILY_SESSIONS = intPreferencesKey("max_daily_sessions")
        val SAVE_BUNDLE_ENABLED = booleanPreferencesKey("save_bundle_enabled")
        val DRIVE_AUTO_UPLOAD_ENABLED = booleanPreferencesKey("drive_auto_upload_enabled")
        val DRIVE_FOLDER_NAME = stringPreferencesKey("drive_folder_name")
        val DRIVE_CUSTOM_URL = stringPreferencesKey("drive_custom_url")
        val DRIVE_FOLDER_WEB_LINK = stringPreferencesKey("drive_folder_web_link")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val SHOW_BUNDLED_TEMPLATES = booleanPreferencesKey("show_bundled_templates")
        val DISABLED_TEMPLATE_IDS = stringSetPreferencesKey("disabled_template_ids")
    }

    val settings: Flow<PhotoboothSettings> = context.settingsDataStore.data.map { prefs ->
        val facingRaw = prefs[Keys.CAMERA_FACING] ?: CameraFacing.FRONT.name
        val facing = runCatching { CameraFacing.valueOf(facingRaw) }
            .getOrDefault(CameraFacing.FRONT)

        val saveFolder = prefs[Keys.SAVE_FOLDER]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: PhotoboothSettings.DEFAULT_SAVE_FOLDER

        val pinHash = prefs[Keys.ADMIN_PIN_HASH]
            ?.takeIf { it.isNotBlank() }
            ?: PinHasher.hash(PinHasher.DEFAULT_ADMIN_PIN)

        val driveFolderName = prefs[Keys.DRIVE_FOLDER_NAME]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: PhotoboothSettings.DEFAULT_DRIVE_FOLDER

        val voucherCode = prefs[Keys.SESSION_VOUCHER_CODE]
            ?.filter(Char::isDigit)
            ?.takeIf { it.isNotEmpty() }
            ?: PhotoboothSettings.DEFAULT_VOUCHER_CODE

        PhotoboothSettings(
            countdownSeconds = (prefs[Keys.COUNTDOWN_SECONDS] ?: 3).coerceIn(1, 10),
            photosPerSession = (prefs[Keys.PHOTOS_PER_SESSION] ?: 3).coerceIn(1, 4),
            cameraFacing = facing,
            mirrorPreview = prefs[Keys.MIRROR_PREVIEW] ?: true,
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true,
            framingGuideEnabled = prefs[Keys.FRAMING_GUIDE_ENABLED] ?: true,
            saveFolder = saveFolder,
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            thankYouText = prefs[Keys.THANK_YOU_TEXT] ?: "",
            eventFooterText = prefs[Keys.EVENT_FOOTER_TEXT] ?: "",
            autoPrintEnabled = prefs[Keys.AUTO_PRINT_ENABLED] ?: false,
            lockedLutId = prefs[Keys.LOCKED_LUT_ID] ?: "",
            exportMp4Enabled = prefs[Keys.EXPORT_MP4_ENABLED] ?: true,
            homeBannerPath = prefs[Keys.HOME_BANNER_PATH] ?: "",
            adminPinHash = pinHash,
            idleTimeoutSeconds = (prefs[Keys.IDLE_TIMEOUT_SECONDS] ?: 30).coerceIn(5, 300),
            kioskModeEnabled = prefs[Keys.KIOSK_MODE_ENABLED] ?: false,
            sessionVoucherEnabled = prefs[Keys.SESSION_VOUCHER_ENABLED] ?: false,
            sessionVoucherCode = voucherCode,
            maxDailySessions = (prefs[Keys.MAX_DAILY_SESSIONS] ?: 0).coerceAtLeast(0),
            saveBundleEnabled = prefs[Keys.SAVE_BUNDLE_ENABLED] ?: true,
            driveAutoUploadEnabled = prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] ?: false,
            driveFolderName = driveFolderName,
            driveCustomUrl = prefs[Keys.DRIVE_CUSTOM_URL] ?: "",
            driveFolderWebLink = prefs[Keys.DRIVE_FOLDER_WEB_LINK] ?: "",
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL] ?: "",
            showBundledTemplates = prefs[Keys.SHOW_BUNDLED_TEMPLATES] ?: true,
            disabledTemplateIds = prefs[Keys.DISABLED_TEMPLATE_IDS] ?: emptySet()
        )
    }

    suspend fun updateSessionSettings(
        countdownSeconds: Int,
        photosPerSession: Int,
        cameraFacing: CameraFacing,
        mirrorPreview: Boolean,
        soundEffectsEnabled: Boolean,
        framingGuideEnabled: Boolean,
        idleTimeoutSeconds: Int
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COUNTDOWN_SECONDS] = countdownSeconds.coerceIn(1, 10)
            prefs[Keys.PHOTOS_PER_SESSION] = photosPerSession.coerceIn(1, 4)
            prefs[Keys.CAMERA_FACING] = cameraFacing.name
            prefs[Keys.MIRROR_PREVIEW] = mirrorPreview
            prefs[Keys.SOUND_EFFECTS_ENABLED] = soundEffectsEnabled
            prefs[Keys.FRAMING_GUIDE_ENABLED] = framingGuideEnabled
            prefs[Keys.IDLE_TIMEOUT_SECONDS] = idleTimeoutSeconds.coerceIn(5, 300)
        }
    }

    suspend fun updateOutputSettings(
        saveFolder: String,
        printerName: String,
        thankYouText: String,
        eventFooterText: String,
        autoPrintEnabled: Boolean,
        saveBundleEnabled: Boolean,
        exportMp4Enabled: Boolean
    ) {
        val sanitizedFolder = saveFolder
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .ifEmpty { PhotoboothSettings.DEFAULT_SAVE_FOLDER }

        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVE_FOLDER] = sanitizedFolder
            prefs[Keys.PRINTER_NAME] = printerName.trim()
            prefs[Keys.THANK_YOU_TEXT] = thankYouText.trim()
            prefs[Keys.EVENT_FOOTER_TEXT] = eventFooterText.trim()
            prefs[Keys.AUTO_PRINT_ENABLED] = autoPrintEnabled
            prefs[Keys.SAVE_BUNDLE_ENABLED] = saveBundleEnabled
            prefs[Keys.EXPORT_MP4_ENABLED] = exportMp4Enabled
        }
    }

    suspend fun updateLockedLutId(lutId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOCKED_LUT_ID] = lutId
        }
    }

    suspend fun updateHomeBannerPath(path: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HOME_BANNER_PATH] = path
        }
    }

    suspend fun updateEventAccessSettings(
        voucherEnabled: Boolean,
        voucherCode: String,
        maxDailySessions: Int
    ) {
        val sanitizedCode = voucherCode.filter(Char::isDigit).take(6).ifEmpty {
            PhotoboothSettings.DEFAULT_VOUCHER_CODE
        }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SESSION_VOUCHER_ENABLED] = voucherEnabled
            prefs[Keys.SESSION_VOUCHER_CODE] = sanitizedCode
            prefs[Keys.MAX_DAILY_SESSIONS] = maxDailySessions.coerceAtLeast(0)
        }
    }

    suspend fun updateAdminPin(newPin: String) {
        require(newPin.length == 4 && newPin.all { it.isDigit() }) {
            "PIN must be 4 digits"
        }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN_HASH] = PinHasher.hash(newPin)
        }
    }

    suspend fun updateKioskMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.KIOSK_MODE_ENABLED] = enabled
        }
    }

    suspend fun updateDriveSettings(
        autoUploadEnabled: Boolean,
        folderName: String,
        customUrl: String = ""
    ) {
        val sanitizedFolder = folderName
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .ifEmpty { PhotoboothSettings.DEFAULT_DRIVE_FOLDER }

        val normalizedUrl = normalizeDriveUrl(customUrl)

        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] = autoUploadEnabled
            prefs[Keys.DRIVE_FOLDER_NAME] = sanitizedFolder
            prefs[Keys.DRIVE_CUSTOM_URL] = normalizedUrl
        }
    }

    suspend fun updateDriveFolderWebLink(webLink: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIVE_FOLDER_WEB_LINK] = webLink.trim()
        }
    }

    suspend fun updateDriveAccountEmail(email: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIVE_ACCOUNT_EMAIL] = email.trim()
            if (email.isBlank()) {
                prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] = false
                prefs[Keys.DRIVE_FOLDER_WEB_LINK] = ""
            }
        }
    }

    suspend fun updateShowBundledTemplates(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SHOW_BUNDLED_TEMPLATES] = enabled
        }
    }

    suspend fun setTemplateEnabled(templateId: String, enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.DISABLED_TEMPLATE_IDS]?.toMutableSet() ?: mutableSetOf()
            if (enabled) {
                current.remove(templateId)
            } else {
                current.add(templateId)
            }
            prefs[Keys.DISABLED_TEMPLATE_IDS] = current
        }
    }

    companion object {
        fun normalizeDriveUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
