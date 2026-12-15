package com.photobooth.photobooth.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val saveFolder: String = DEFAULT_SAVE_FOLDER,
    val printerName: String = "",
    val thankYouText: String = "",
    val adminPinHash: String = PinHasher.hash(PinHasher.DEFAULT_ADMIN_PIN),
    val idleTimeoutSeconds: Int = 30,
    val kioskModeEnabled: Boolean = false,
    val saveBundleEnabled: Boolean = true,
    val driveAutoUploadEnabled: Boolean = false,
    val driveFolderName: String = DEFAULT_DRIVE_FOLDER,
    val driveAccountEmail: String = ""
) {
    companion object {
        const val DEFAULT_SAVE_FOLDER = "Photobooth"
        const val DEFAULT_DRIVE_FOLDER = "Photobooth"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val COUNTDOWN_SECONDS = intPreferencesKey("countdown_seconds")
        val PHOTOS_PER_SESSION = intPreferencesKey("photos_per_session")
        val CAMERA_FACING = stringPreferencesKey("camera_facing")
        val MIRROR_PREVIEW = booleanPreferencesKey("mirror_preview")
        val SAVE_FOLDER = stringPreferencesKey("save_folder")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val THANK_YOU_TEXT = stringPreferencesKey("thank_you_text")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val IDLE_TIMEOUT_SECONDS = intPreferencesKey("idle_timeout_seconds")
        val KIOSK_MODE_ENABLED = booleanPreferencesKey("kiosk_mode_enabled")
        val SAVE_BUNDLE_ENABLED = booleanPreferencesKey("save_bundle_enabled")
        val DRIVE_AUTO_UPLOAD_ENABLED = booleanPreferencesKey("drive_auto_upload_enabled")
        val DRIVE_FOLDER_NAME = stringPreferencesKey("drive_folder_name")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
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

        PhotoboothSettings(
            countdownSeconds = (prefs[Keys.COUNTDOWN_SECONDS] ?: 3).coerceIn(1, 10),
            photosPerSession = (prefs[Keys.PHOTOS_PER_SESSION] ?: 3).coerceIn(1, 4),
            cameraFacing = facing,
            mirrorPreview = prefs[Keys.MIRROR_PREVIEW] ?: true,
            saveFolder = saveFolder,
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            thankYouText = prefs[Keys.THANK_YOU_TEXT] ?: "",
            adminPinHash = pinHash,
            idleTimeoutSeconds = (prefs[Keys.IDLE_TIMEOUT_SECONDS] ?: 30).coerceIn(5, 300),
            kioskModeEnabled = prefs[Keys.KIOSK_MODE_ENABLED] ?: false,
            saveBundleEnabled = prefs[Keys.SAVE_BUNDLE_ENABLED] ?: true,
            driveAutoUploadEnabled = prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] ?: false,
            driveFolderName = driveFolderName,
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL] ?: ""
        )
    }

    suspend fun updateSessionSettings(
        countdownSeconds: Int,
        photosPerSession: Int,
        cameraFacing: CameraFacing,
        mirrorPreview: Boolean,
        idleTimeoutSeconds: Int
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COUNTDOWN_SECONDS] = countdownSeconds.coerceIn(1, 10)
            prefs[Keys.PHOTOS_PER_SESSION] = photosPerSession.coerceIn(1, 4)
            prefs[Keys.CAMERA_FACING] = cameraFacing.name
            prefs[Keys.MIRROR_PREVIEW] = mirrorPreview
            prefs[Keys.IDLE_TIMEOUT_SECONDS] = idleTimeoutSeconds.coerceIn(5, 300)
        }
    }

    suspend fun updateOutputSettings(
        saveFolder: String,
        printerName: String,
        thankYouText: String,
        saveBundleEnabled: Boolean = true
    ) {
        val sanitizedFolder = saveFolder
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .ifEmpty { PhotoboothSettings.DEFAULT_SAVE_FOLDER }

        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVE_FOLDER] = sanitizedFolder
            prefs[Keys.PRINTER_NAME] = printerName.trim()
            prefs[Keys.THANK_YOU_TEXT] = thankYouText.trim()
            prefs[Keys.SAVE_BUNDLE_ENABLED] = saveBundleEnabled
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
        folderName: String
    ) {
        val cleanFolder = folderName
            .trim()
            .ifEmpty { PhotoboothSettings.DEFAULT_DRIVE_FOLDER }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] = autoUploadEnabled
            prefs[Keys.DRIVE_FOLDER_NAME] = cleanFolder
        }
    }

    suspend fun updateDriveAccountEmail(email: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DRIVE_ACCOUNT_EMAIL] = email.trim()
            if (email.isBlank()) {
                prefs[Keys.DRIVE_AUTO_UPLOAD_ENABLED] = false
            }
        }
    }
}
