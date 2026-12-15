package com.photobooth.photobooth

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.photobooth.photobooth.camera.CameraController
import com.photobooth.photobooth.data.db.PhotoboothDatabase
import com.photobooth.photobooth.data.drive.GoogleDriveAuthManager
import com.photobooth.photobooth.data.repository.SessionRepository
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.data.settings.CameraFacing
import com.photobooth.photobooth.data.settings.PhotoboothSettings
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.PhotoFilter
import com.photobooth.photobooth.domain.model.PlacedSticker
import com.photobooth.photobooth.domain.model.StickerAsset
import com.photobooth.photobooth.domain.model.Template
import com.photobooth.photobooth.domain.usecase.ComposeGifUseCase
import com.photobooth.photobooth.domain.usecase.ComposePhotoUseCase
import com.photobooth.photobooth.domain.usecase.EnqueueDriveUploadUseCase
import com.photobooth.photobooth.domain.usecase.SaveSessionUseCase
import com.photobooth.photobooth.domain.usecase.SaveToGalleryUseCase
import com.photobooth.photobooth.print.PhotoboothPrintHelper
import com.photobooth.photobooth.ui.admin.AdminPinDialog
import com.photobooth.photobooth.ui.admin.AdminScreen
import com.photobooth.photobooth.ui.admin.AdminViewModel
import com.photobooth.photobooth.ui.capture.CaptureScreen
import com.photobooth.photobooth.ui.capture.CaptureViewModel
import com.photobooth.photobooth.ui.home.HomeScreen
import com.photobooth.photobooth.ui.mode.ModeScreen
import com.photobooth.photobooth.ui.permission.CameraPermissionScreen
import com.photobooth.photobooth.ui.processing.ProcessingScreen
import com.photobooth.photobooth.ui.processing.ProcessingViewModel
import com.photobooth.photobooth.ui.result.ResultScreen
import com.photobooth.photobooth.ui.result.ResultViewModel
import com.photobooth.photobooth.ui.review.ReviewScreen
import com.photobooth.photobooth.ui.template.TemplateScreen
import com.photobooth.photobooth.ui.template.TemplateViewModel
import com.photobooth.photobooth.ui.theme.PhotoboothTheme
import com.photobooth.photobooth.util.SessionStorageHelper
import com.photobooth.photobooth.util.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var sessionStorageHelper: SessionStorageHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveKioskBars()

        sessionStorageHelper = SessionStorageHelper(applicationContext)
        // Discard any leftover unfinished session files if the app closed unexpectedly.
        lifecycleScope.launch {
            sessionStorageHelper.cleanupActiveSession()
        }

        val database = PhotoboothDatabase.getInstance(applicationContext)
        val settingsRepository = SettingsRepository(applicationContext)
        val templateRepository = TemplateRepository(applicationContext)
        val sessionRepository = SessionRepository(database.sessionDao())
        val composePhotoUseCase = ComposePhotoUseCase()
        val composeGifUseCase = ComposeGifUseCase(composePhotoUseCase)
        val saveSessionUseCase = SaveSessionUseCase(sessionRepository)
        val enqueueDriveUploadUseCase = EnqueueDriveUploadUseCase(applicationContext)
        val driveAuthManager = GoogleDriveAuthManager(applicationContext)
        val saveToGalleryUseCase = SaveToGalleryUseCase(applicationContext)
        val storageHelper = StorageHelper(applicationContext)

        // Resume any pending Google Drive uploads left from an earlier offline session.
        lifecycleScope.launch {
            if (sessionRepository.getPendingOrFailedSessions().isNotEmpty()) {
                enqueueDriveUploadUseCase()
            }
        }

        // Apply Lock Task kiosk mode whenever the Admin security toggle changes.
        lifecycleScope.launch {
            settingsRepository.settings
                .map { it.kioskModeEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    applyKioskLockTask(enabled)
                }
        }

        setContent {
            PhotoboothTheme {
                PhotoboothApp(
                    settingsRepository = settingsRepository,
                    templateRepository = templateRepository,
                    sessionRepository = sessionRepository,
                    composePhotoUseCase = composePhotoUseCase,
                    composeGifUseCase = composeGifUseCase,
                    saveSessionUseCase = saveSessionUseCase,
                    enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                    driveAuthManager = driveAuthManager,
                    saveToGalleryUseCase = saveToGalleryUseCase,
                    sessionStorageHelper = sessionStorageHelper,
                    storageHelper = storageHelper
                )
            }
        }
    }

    private fun applyKioskLockTask(enabled: Boolean) {
        val activityManager = getSystemService(ActivityManager::class.java)
        val currentlyLocked =
            activityManager?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        if (enabled && !currentlyLocked) {
            runCatching { startLockTask() }
        } else if (!enabled && currentlyLocked) {
            runCatching { stopLockTask() }
        }
    }

    private fun enableImmersiveKioskBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

data class SessionDraft(
    val mode: CaptureMode = CaptureMode.SINGLE,
    val template: Template? = null,
    val capturedPhotoPaths: List<String> = emptyList(),
    val retakeIndex: Int? = null,
    val selectedFilter: PhotoFilter = PhotoFilter.NONE,
    val placedStickers: List<PlacedSticker> = emptyList()
)

class SessionFlowViewModel : ViewModel() {
    private val _draft = MutableStateFlow(SessionDraft())
    val draft: StateFlow<SessionDraft> = _draft.asStateFlow()

    fun selectMode(mode: CaptureMode) {
        _draft.update {
            it.copy(
                mode = mode,
                template = null,
                capturedPhotoPaths = emptyList(),
                retakeIndex = null,
                selectedFilter = PhotoFilter.NONE,
                placedStickers = emptyList()
            )
        }
    }

    fun selectTemplate(template: Template) {
        _draft.update {
            it.copy(
                template = template,
                capturedPhotoPaths = emptyList(),
                retakeIndex = null,
                selectedFilter = PhotoFilter.NONE,
                placedStickers = emptyList()
            )
        }
    }

    fun applyCapturedPhotos(newPaths: List<String>) {
        _draft.update { current ->
            val retakeIdx = current.retakeIndex
            if (retakeIdx != null && retakeIdx in current.capturedPhotoPaths.indices && newPaths.size == 1) {
                val oldPath = current.capturedPhotoPaths[retakeIdx]
                if (oldPath != newPaths.first()) {
                    File(oldPath).delete()
                }
                val updated = current.capturedPhotoPaths.toMutableList().apply {
                    set(retakeIdx, newPaths.first())
                }
                current.copy(capturedPhotoPaths = updated, retakeIndex = null)
            } else {
                current.copy(capturedPhotoPaths = newPaths, retakeIndex = null)
            }
        }
    }

    fun selectFilter(filter: PhotoFilter) {
        _draft.update { it.copy(selectedFilter = filter) }
    }

    fun addSticker(asset: StickerAsset) {
        val offsetIndex = _draft.value.placedStickers.size % 4
        val sticker = PlacedSticker(
            id = UUID.randomUUID().toString(),
            asset = asset,
            normalizedX = (0.35f + offsetIndex * 0.1f).coerceIn(0.15f, 0.85f),
            normalizedY = (0.28f + offsetIndex * 0.08f).coerceIn(0.15f, 0.85f)
        )
        _draft.update { it.copy(placedStickers = it.placedStickers + sticker) }
    }

    fun moveSticker(id: String, deltaX: Float, deltaY: Float) {
        _draft.update { current ->
            current.copy(
                placedStickers = current.placedStickers.map { sticker ->
                    if (sticker.id == id) {
                        sticker.copy(
                            normalizedX = (sticker.normalizedX + deltaX).coerceIn(0.05f, 0.95f),
                            normalizedY = (sticker.normalizedY + deltaY).coerceIn(0.05f, 0.95f)
                        )
                    } else {
                        sticker
                    }
                }
            )
        }
    }

    fun removeSticker(id: String) {
        _draft.update { current ->
            current.copy(placedStickers = current.placedStickers.filterNot { it.id == id })
        }
    }

    fun clearStickers() {
        _draft.update { it.copy(placedStickers = emptyList()) }
    }

    fun startSingleRetake(index: Int) {
        _draft.update { it.copy(retakeIndex = index) }
    }

    fun clearRetakeFlag() {
        _draft.update { it.copy(retakeIndex = null) }
    }

    fun clearCapturedPhotos() {
        _draft.value.capturedPhotoPaths.forEach { File(it).delete() }
        _draft.update {
            it.copy(
                capturedPhotoPaths = emptyList(),
                retakeIndex = null,
                selectedFilter = PhotoFilter.NONE,
                placedStickers = emptyList()
            )
        }
    }

    fun reset() {
        clearCapturedPhotos()
        _draft.value = SessionDraft()
    }
}

private object Routes {
    const val HOME = "home"
    const val MODE = "mode"
    const val TEMPLATE = "template"
    const val CAPTURE = "capture"
    const val REVIEW = "review"
    const val PROCESSING = "processing"
    const val RESULT = "result?path={path}&sessionId={sessionId}"
    const val ADMIN = "admin"

    fun result(filePath: String, sessionId: Long): String =
        "result?path=${Uri.encode(filePath)}&sessionId=$sessionId"
}

@Composable
private fun PhotoboothApp(
    settingsRepository: SettingsRepository,
    templateRepository: TemplateRepository,
    sessionRepository: SessionRepository,
    composePhotoUseCase: ComposePhotoUseCase,
    composeGifUseCase: ComposeGifUseCase,
    saveSessionUseCase: SaveSessionUseCase,
    enqueueDriveUploadUseCase: EnqueueDriveUploadUseCase,
    driveAuthManager: GoogleDriveAuthManager,
    saveToGalleryUseCase: SaveToGalleryUseCase,
    sessionStorageHelper: SessionStorageHelper,
    storageHelper: StorageHelper
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            permanentlyDenied = permissionRequestedOnce &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.CAMERA
                )
        }
    }

    // Re-check camera permission when returning from system Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = granted
                if (granted) {
                    permanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!hasCameraPermission) {
        CameraPermissionScreen(
            permanentlyDenied = permanentlyDenied,
            onRequestPermission = {
                permissionRequestedOnce = true
                permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onOpenSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    val navController = rememberNavController()
    val cameraController = remember(context) { CameraController(context.applicationContext) }
    val printHelper = remember(activity) { PhotoboothPrintHelper(activity) }
    val sessionFlowViewModel: SessionFlowViewModel = viewModel()
    val sessionDraft by sessionFlowViewModel.draft.collectAsStateWithLifecycle()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = PhotoboothSettings()
    )

    var showAdminPinDialog by remember { mutableStateOf(false) }
    var showStorageBlockedDialog by remember { mutableStateOf(false) }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                showStorageBlockedDialog = showStorageBlockedDialog,
                onDismissStorageDialog = { showStorageBlockedDialog = false },
                onStartSession = {
                    if (storageHelper.isStorageCriticallyLow()) {
                        showStorageBlockedDialog = true
                    } else {
                        sessionFlowViewModel.reset()
                        navController.navigate(Routes.MODE)
                    }
                },
                onOpenAdminPin = {
                    showAdminPinDialog = true
                }
            )
        }

        composable(Routes.MODE) {
            ModeScreen(
                onSelectMode = { mode ->
                    sessionFlowViewModel.selectMode(mode)
                    navController.navigate(Routes.TEMPLATE)
                },
                onBackHome = {
                    sessionFlowViewModel.reset()
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }

        composable(Routes.TEMPLATE) {
            val templateViewModel: TemplateViewModel = viewModel(
                key = "template_${sessionDraft.mode.name}",
                factory = TemplateViewModel.Factory(
                    mode = sessionDraft.mode,
                    templateRepository = templateRepository
                )
            )
            TemplateScreen(
                viewModel = templateViewModel,
                onContinue = { template ->
                    sessionFlowViewModel.selectTemplate(template)
                    navController.navigate(Routes.CAPTURE)
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Routes.CAPTURE) {
            val isGifMode = sessionDraft.mode == CaptureMode.GIF
            val totalForSession = if (isGifMode) {
                GIF_FRAME_COUNT
            } else {
                sessionDraft.template?.slots?.size ?: 1
            }
            val retakeIndex = sessionDraft.retakeIndex
            val totalShotsToCapture = if (retakeIndex != null) 1 else totalForSession
            val displayStartNumber = if (retakeIndex != null) retakeIndex + 1 else 1
            val interShotDelayMs = if (isGifMode) 500L else 1500L
            val countdownEveryShot = !isGifMode

            val captureViewModel: CaptureViewModel = viewModel(
                key = "capture_${sessionDraft.mode.name}_${sessionDraft.template?.id}_${retakeIndex ?: "all"}",
                factory = CaptureViewModel.Factory(
                    totalShotsToCapture = totalShotsToCapture,
                    displayStartNumber = displayStartNumber,
                    displayTotalCount = totalForSession,
                    interShotDelayMs = interShotDelayMs,
                    countdownEveryShot = countdownEveryShot,
                    cameraController = cameraController,
                    settingsRepository = settingsRepository,
                    storageHelper = sessionStorageHelper
                )
            )
            CaptureScreen(
                viewModel = captureViewModel,
                cameraController = cameraController,
                onCompleted = { photoPaths ->
                    sessionFlowViewModel.applyCapturedPhotos(photoPaths)
                    navController.navigate(Routes.REVIEW) {
                        popUpTo(Routes.TEMPLATE)
                    }
                },
                onBackHome = {
                    sessionFlowViewModel.clearRetakeFlag()
                    if (retakeIndex != null) {
                        navController.popBackStack()
                    } else {
                        sessionFlowViewModel.reset()
                        coroutineScope.launch { sessionStorageHelper.cleanupActiveSession() }
                        navController.popBackStack(Routes.HOME, inclusive = false)
                    }
                }
            )
        }

        composable(Routes.REVIEW) {
            val mirrorPreview =
                settings.cameraFacing == CameraFacing.FRONT && settings.mirrorPreview
            ReviewScreen(
                mode = sessionDraft.mode,
                photoPaths = sessionDraft.capturedPhotoPaths,
                mirrorPreview = mirrorPreview,
                selectedFilter = sessionDraft.selectedFilter,
                placedStickers = sessionDraft.placedStickers,
                onSelectFilter = sessionFlowViewModel::selectFilter,
                onAddSticker = sessionFlowViewModel::addSticker,
                onMoveSticker = sessionFlowViewModel::moveSticker,
                onRemoveSticker = sessionFlowViewModel::removeSticker,
                onClearStickers = sessionFlowViewModel::clearStickers,
                onRetakeAll = {
                    sessionFlowViewModel.clearCapturedPhotos()
                    navController.navigate(Routes.CAPTURE) {
                        popUpTo(Routes.TEMPLATE)
                    }
                },
                onRetakeSingle = { index ->
                    sessionFlowViewModel.startSingleRetake(index)
                    navController.navigate(Routes.CAPTURE)
                },
                onContinue = {
                    navController.navigate(Routes.PROCESSING)
                }
            )
        }

        composable(Routes.PROCESSING) {
            val template = sessionDraft.template
            if (template == null || sessionDraft.capturedPhotoPaths.isEmpty()) {
                LaunchedEffect(Unit) {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
                return@composable
            }

            val processingViewModel: ProcessingViewModel = viewModel(
                factory = ProcessingViewModel.Factory(
                    mode = sessionDraft.mode,
                    template = template,
                    photoPaths = sessionDraft.capturedPhotoPaths,
                    filter = sessionDraft.selectedFilter,
                    stickers = sessionDraft.placedStickers,
                    settingsRepository = settingsRepository,
                    templateRepository = templateRepository,
                    stickerStreamProvider = { asset ->
                        context.applicationContext.assets.open(asset.assetPath)
                    },
                    composePhotoUseCase = composePhotoUseCase,
                    composeGifUseCase = composeGifUseCase,
                    saveSessionUseCase = saveSessionUseCase,
                    saveToGalleryUseCase = saveToGalleryUseCase,
                    enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                    storageHelper = sessionStorageHelper
                )
            )
            ProcessingScreen(
                viewModel = processingViewModel,
                onCompleted = { resultFilePath, sessionId ->
                    navController.navigate(Routes.result(resultFilePath, sessionId)) {
                        popUpTo(Routes.HOME)
                    }
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = Routes.RESULT,
            arguments = listOf(
                navArgument("path") { type = NavType.StringType },
                navArgument("sessionId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val path = backStackEntry.arguments?.getString("path").orEmpty()
            val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L
            val resultViewModel: ResultViewModel = viewModel(
                factory = ResultViewModel.Factory(
                    sessionId = sessionId,
                    resultFilePath = path,
                    settingsRepository = settingsRepository,
                    sessionRepository = sessionRepository,
                    saveToGalleryUseCase = saveToGalleryUseCase,
                    printHelper = printHelper
                )
            )
            ResultScreen(
                viewModel = resultViewModel,
                onDone = {
                    sessionFlowViewModel.reset()
                    coroutineScope.launch { sessionStorageHelper.cleanupActiveSession() }
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }

        composable(Routes.ADMIN) {
            val adminViewModel: AdminViewModel = viewModel(
                factory = AdminViewModel.Factory(
                    templateRepository = templateRepository,
                    settingsRepository = settingsRepository,
                    sessionRepository = sessionRepository,
                    driveAuthManager = driveAuthManager,
                    enqueueDriveUploadUseCase = enqueueDriveUploadUseCase,
                    storageHelper = storageHelper
                )
            )
            AdminScreen(
                viewModel = adminViewModel,
                onExit = {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }
    }

    if (showAdminPinDialog) {
        AdminPinDialog(
            expectedPinHash = settings.adminPinHash,
            onDismiss = { showAdminPinDialog = false },
            onSuccess = {
                showAdminPinDialog = false
                navController.navigate(Routes.ADMIN) {
                    launchSingleTop = true
                }
            }
        )
    }
}

private const val GIF_FRAME_COUNT = 4
