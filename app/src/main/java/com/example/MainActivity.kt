package com.example

import android.Manifest
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.db.ApkEntryEntity
import com.example.services.EminiAccessibilityService
import com.example.services.EminiNotificationListenerService
import com.example.services.EminiTileService
import com.example.ui.EminiViewModel
import com.example.ui.components.ApkQrSheet
import com.example.ui.components.PhotoEditorSheet
import com.example.ui.components.ProminentDisclosureDialog
import com.example.ui.screens.ApkHubScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.PermissionStatuses
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.RepoFilesSheet
import com.example.ui.theme.EminiTheme
import com.example.ui.theme.InkMuted
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianElevated

enum class EminiTab(val label: String, val icon: ImageVector, val testTag: String) {
    ASSISTANT("Emini", Icons.Rounded.AutoAwesome, "tab_assistant"),
    MODELS("Models", Icons.Rounded.Hub, "tab_models"),
    APK("APK", Icons.Rounded.InstallMobile, "tab_apk"),
    CONTROL("Control", Icons.Rounded.Tune, "tab_control")
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"
    }

    private val viewModel: EminiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleVoiceIntent(intent)

        setContent {
            EminiTheme {
                EminiAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleVoiceIntent(intent)
    }

    private fun handleVoiceIntent(intent: Intent?) {
        val shouldStart = intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true ||
            intent?.action == Intent.ACTION_ASSIST ||
            intent?.action == Intent.ACTION_VOICE_COMMAND
        if (shouldStart) {
            val micGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (micGranted) viewModel.startVoiceListening()
        }
    }
}

@Composable
private fun EminiAppRoot(viewModel: EminiViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeTab by remember { mutableStateOf(EminiTab.ASSISTANT) }
    var showPhotoSheet by remember { mutableStateOf(false) }
    var activeQrEntry by remember { mutableStateOf<ApkEntryEntity?>(null) }
    var showA11yDisclosure by remember { mutableStateOf(false) }
    var showNotifDisclosure by remember { mutableStateOf(false) }
    var statusTick by remember { mutableIntStateOf(0) }

    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val switchBanner by viewModel.lastSwitchBanner.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val actionQueue by viewModel.actionQueue.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val healthMap by viewModel.healthSnapshots.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncingModels.collectAsStateWithLifecycle()
    val hfQuery by viewModel.hfQuery.collectAsStateWithLifecycle()
    val hfFilter by viewModel.hfFilter.collectAsStateWithLifecycle()
    val hfSearching by viewModel.hfSearching.collectAsStateWithLifecycle()
    val hfError by viewModel.hfError.collectAsStateWithLifecycle()
    val hfResults by viewModel.hfResults.collectAsStateWithLifecycle()
    val localModels by viewModel.localModels.collectAsStateWithLifecycle()
    val inspectedRepo by viewModel.inspectedRepo.collectAsStateWithLifecycle()
    val inspectedFiles by viewModel.inspectedFiles.collectAsStateWithLifecycle()
    val inspectedLoading by viewModel.inspectedLoading.collectAsStateWithLifecycle()
    val inspectedError by viewModel.inspectedError.collectAsStateWithLifecycle()
    val apkEntries by viewModel.apkEntries.collectAsStateWithLifecycle()
    val ghFetching by viewModel.ghFetching.collectAsStateWithLifecycle()
    val ghStatus by viewModel.ghStatus.collectAsStateWithLifecycle()
    val wakePhrases by viewModel.wakePhrases.collectAsStateWithLifecycle()
    val wakeEngineStatus by viewModel.wakeEngineStatus.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val a11yConnected by EminiAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val notifListenerConnected by EminiNotificationListenerService.isConnected.collectAsStateWithLifecycle()
    val cropSourceUri by viewModel.activeCropUri.collectAsStateWithLifecycle()

    val openPhotoSignal by viewModel.openPhotoEditorSignal.collectAsStateWithLifecycle()
    val openApkSignal by viewModel.openApkHubSignal.collectAsStateWithLifecycle()
    val openPermsSignal by viewModel.openPermissionsSignal.collectAsStateWithLifecycle()

    // Refresh permission flags when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) statusTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Sub-tab BackHandler returns cleanly to Assistant tab
    BackHandler(enabled = activeTab != EminiTab.ASSISTANT) {
        activeTab = EminiTab.ASSISTANT
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        statusTick++
        if (granted) viewModel.startVoiceListening()
        else Toast.makeText(context, "Microphone permission is required for voice commands.", Toast.LENGTH_SHORT).show()
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { statusTick++ }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { statusTick++ }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.attachFile(uri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setCropSourceUri(uri)
            showPhotoSheet = true
        }
    }

    LaunchedEffect(openPhotoSignal) {
        if (openPhotoSignal) {
            viewModel.consumePhotoEditorSignal()
            showPhotoSheet = true
        }
    }
    LaunchedEffect(openApkSignal) {
        if (openApkSignal) {
            viewModel.consumeApkHubSignal()
            activeTab = EminiTab.APK
        }
    }
    LaunchedEffect(openPermsSignal) {
        if (openPermsSignal) {
            viewModel.consumePermissionsSignal()
            activeTab = EminiTab.CONTROL
        }
    }

    val permissionStatuses = remember(statusTick, a11yConnected, notifListenerConnected) {
        val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
        val overlayOk = Settings.canDrawOverlays(context)
        val isAssistant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
        } else false
        PermissionStatuses(
            micGranted = micOk,
            notificationsGranted = notifOk,
            overlayGranted = overlayOk,
            accessibilityConnected = a11yConnected,
            notificationListenerConnected = notifListenerConnected,
            isDefaultAssistant = isAssistant,
            linkedAppsCount = viewModel.getInstalledAppsCount()
        )
    }

    val triggerOrbClick = {
        if (orbState == com.example.ui.OrbState.LISTENING) {
            viewModel.stopVoiceListening()
        } else if (permissionStatuses.micGranted) {
            viewModel.startVoiceListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val requestAssistantRole = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
            } else {
                context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
            }
        } else {
            context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }
    }

    val requestOverlayPermission = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    }

    val requestQuickTile: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = context.getSystemService(StatusBarManager::class.java)
            sbm?.requestAddTileService(
                ComponentName(context, EminiTileService::class.java),
                context.getString(R.string.tile_label),
                Icon.createWithResource(context, R.mipmap.ic_launcher_round),
                context.mainExecutor
            ) { }
        } else {
            Toast.makeText(context, "Pull down Quick Settings and drag \"Ask Emini\" tile.", Toast.LENGTH_LONG).show()
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_liquid_backdrop_1798631694991)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianDeep)
    ) {
        // Atmospheric liquid glass caustic backdrop artwork
        AsyncImage(
            model = R.drawable.img_liquid_backdrop_1798631694991,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.72f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x55060914), Color(0x88060914), Color(0xCC060914))
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                NavigationBar(
                    containerColor = ObsidianElevated.copy(alpha = 0.86f),
                    tonalElevation = 0.dp
                ) {
                    EminiTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            modifier = Modifier.testTag(tab.testTag),
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = LiquidCyan,
                                selectedTextColor = LiquidCyan,
                                unselectedIconColor = InkMuted,
                                unselectedTextColor = InkMuted,
                                indicatorColor = LiquidCyan.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeTab) {
                    EminiTab.ASSISTANT -> AssistantScreen(
                        orbState = orbState,
                        audioLevel = audioLevel,
                        partialTranscript = partialTranscript,
                        statusMessage = statusMessage,
                        switchBanner = switchBanner,
                        settings = settings,
                        apiKeyConfigured = viewModel.apiKeyConfigured,
                        messages = messages,
                        actionQueue = actionQueue,
                        pendingAttachment = pendingAttachment,
                        onOrbClick = triggerOrbClick,
                        onSubmitText = { viewModel.submitCommand(it) },
                        onAttachAnyFile = { filePickerLauncher.launch(arrayOf("*/*")) },
                        onOpenPhotoCrop = { showPhotoSheet = true },
                        onOpenApkHub = { activeTab = EminiTab.APK },
                        onClearAttachment = { viewModel.clearAttachment() },
                        onClearQueue = { viewModel.clearActionQueue() },
                        onClearChat = { viewModel.clearChatHistory() },
                        onDismissBanner = { viewModel.dismissSwitchBanner() }
                    )

                    EminiTab.MODELS -> ModelsScreen(
                        settings = settings,
                        models = models,
                        healthMap = healthMap,
                        isSyncing = isSyncing,
                        hasImageGen = viewModel.hasImageGenCapability,
                        hasVideoGen = viewModel.hasVideoGenCapability,
                        apiKeyConfigured = viewModel.apiKeyConfigured,
                        hfQuery = hfQuery,
                        hfFilter = hfFilter,
                        hfSearching = hfSearching,
                        hfError = hfError,
                        hfResults = hfResults,
                        localModels = localModels,
                        onToggleAutoSwitch = { viewModel.setAutoSwitch(it) },
                        onSelectModel = { viewModel.selectModel(it) },
                        onSelectTimeoutMs = { viewModel.setFailoverTimeoutMs(it) },
                        onSyncLiveModels = { viewModel.syncModels() },
                        onResetHealth = { viewModel.resetModelHealth() },
                        onHfQueryChange = { viewModel.updateHfQuery(it) },
                        onHfFilterSelect = { viewModel.selectHfFilter(it) },
                        onHfSearch = { viewModel.searchOpenModels() },
                        onInspectHfRepo = { viewModel.inspectHfRepo(it) },
                        onCancelDownload = { viewModel.cancelHfDownload(it) },
                        onDeleteLocalModel = { viewModel.deleteLocalModel(it) }
                    )

                    EminiTab.APK -> ApkHubScreen(
                        entries = apkEntries,
                        ghFetching = ghFetching,
                        ghStatus = ghStatus,
                        onFetchGitHubApk = { viewModel.fetchGitHubReleaseApk(it) },
                        onAddEntry = { n, v, u, notes -> viewModel.addApkEntry(n, v, u, notes) },
                        onTogglePin = { viewModel.togglePinApk(it) },
                        onDeleteEntry = { viewModel.deleteApkEntry(it) },
                        onShowQr = { activeQrEntry = it },
                        onAskEminiFindApk = { prompt ->
                            activeTab = EminiTab.ASSISTANT
                            viewModel.submitCommand(prompt)
                        }
                    )

                    EminiTab.CONTROL -> PermissionsScreen(
                        statuses = permissionStatuses,
                        settings = settings,
                        wakeEngineStatus = wakeEngineStatus,
                        wakePhrases = wakePhrases,
                        actionLogs = actionLogs,
                        onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onRequestNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onRequestAssistantRole = requestAssistantRole,
                        onRequestOverlay = requestOverlayPermission,
                        onToggleOverlayService = { viewModel.toggleOverlayService(it) },
                        onRequestAccessibility = {
                            if (settings.accessibilityDisclosureAccepted) {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            } else showA11yDisclosure = true
                        },
                        onRequestNotificationListener = {
                            if (settings.notificationDisclosureAccepted) {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } else showNotifDisclosure = true
                        },
                        onAddQuickTile = requestQuickTile,
                        onToggleOnDeviceWake = { enabled ->
                            if (enabled && !permissionStatuses.micGranted) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleOnDeviceWakeEngine(enabled)
                            }
                        },
                        onTogglePauseScreenOff = { viewModel.setPauseWakeOnScreenOff(it) },
                        onTogglePauseBatterySaver = { viewModel.setPauseWakeOnBatterySaver(it) },
                        onToggleSpeakReplies = { viewModel.setSpeakReplies(it) },
                        onToggleAllowWithoutEmini = { viewModel.setAllowWithoutEmini(it) },
                        onToggleWebSearchAuto = { viewModel.setWebSearchAuto(it) },
                        onAddWakePhrase = { viewModel.addWakePhrase(it) },
                        onToggleWakePhrase = { viewModel.toggleWakePhrase(it) },
                        onDeleteWakePhrase = { viewModel.deleteWakePhrase(it) },
                        onClearLogs = { viewModel.clearLogs() }
                    )
                }
            }
        }
    }

    if (showPhotoSheet) {
        PhotoEditorSheet(
            sourceUri = cropSourceUri,
            onPickAnotherPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onAttachEdited = { bmp -> viewModel.attachEditedBitmap(bmp) },
            onDismiss = { showPhotoSheet = false }
        )
    }

    activeQrEntry?.let { entry ->
        ApkQrSheet(
            entry = entry,
            onDismiss = { activeQrEntry = null }
        )
    }

    inspectedRepo?.let { repo ->
        RepoFilesSheet(
            repo = repo,
            files = inspectedFiles,
            isLoading = inspectedLoading,
            error = inspectedError,
            onStartDownload = { file -> viewModel.startHfDownload(repo.id, file) },
            onDismiss = { viewModel.closeInspectedRepo() }
        )
    }

    if (showA11yDisclosure) {
        ProminentDisclosureDialog(
            title = "Accessibility Service Disclosure",
            body = "Emini uses Android's AccessibilityService API solely to carry out voice-commanded scrolling, verified taps, and navigation actions you request. Screen content is never collected or sent in the background.",
            confirmLabel = "Open Settings",
            onConfirm = {
                viewModel.acceptAccessibilityDisclosure()
                showA11yDisclosure = false
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            onDismiss = { showA11yDisclosure = false }
        )
    }

    if (showNotifDisclosure) {
        ProminentDisclosureDialog(
            title = "Notification Access Disclosure",
            body = "Emini uses NotificationListenerService only when you ask to read aloud or dismiss unread notifications. Notification text is never stored or uploaded automatically.",
            confirmLabel = "Open Settings",
            onConfirm = {
                viewModel.acceptNotificationDisclosure()
                showNotifDisclosure = false
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            onDismiss = { showNotifDisclosure = false }
        )
    }
}
