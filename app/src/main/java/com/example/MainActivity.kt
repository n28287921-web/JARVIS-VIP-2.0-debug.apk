package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.VoiceLanguageMode
import com.example.security.configureAppCheck
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ToolManagerScreen
import com.example.ui.theme.JarvisVipTheme
import com.example.viewmodel.JarvisTab
import com.example.viewmodel.JarvisUiEvent
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory Step 1: Configure Firebase App Check with launch intent before Compose UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            JarvisVipTheme {
                JarvisRootApp()
            }
        }
    }
}

@Composable
private fun JarvisRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: JarvisViewModel = viewModel(
        factory = JarvisViewModel.provideFactory(context)
    )

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val aiUiState by viewModel.aiUiState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tools by viewModel.tools.collectAsStateWithLifecycle()
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val taskHistory by viewModel.taskHistory.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()

    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isWakeWordListening by viewModel.voiceEngine.isWakeWordListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialText.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voiceEngine.audioLevel.collectAsStateWithLifecycle()
    val voiceStatusMessage by viewModel.voiceEngine.voiceStatusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCaptureUri
        if (success && uri != null) {
            scope.launch {
                val bitmap = decodeScaledBitmap(context, uri)
                if (bitmap != null) {
                    viewModel.selectTab(JarvisTab.ASSISTANT)
                    viewModel.analyzePhotoWithGemini(bitmap)
                } else {
                    snackbarHostState.showSnackbar("Unable to read captured image.")
                }
            }
        }
    }

    fun launchCameraCapture() {
        val uri = createTempCaptureUri(context)
        pendingCaptureUri = uri
        takePictureLauncher.launch(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
            pendingMicAction = null
        } else {
            pendingMicAction = null
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for voice commands.")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is required for photo capture.")
            }
        }
    }

    val genericPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Permission granted." else "Permission denied. You can enable it in App Settings."
            )
        }
    }

    fun ensureMicPermissionAndRun(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun ensureCameraAndCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                JarvisUiEvent.LaunchCameraCapture -> ensureCameraAndCapture()
                is JarvisUiEvent.ToastMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    BackHandler(enabled = selectedTab != JarvisTab.ASSISTANT) {
        viewModel.selectTab(JarvisTab.ASSISTANT)
    }

    val navItems = listOf(
        Triple(JarvisTab.ASSISTANT, stringResource(R.string.nav_assistant), Pair(Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)),
        Triple(JarvisTab.AUTOMATE, stringResource(R.string.nav_automation), Pair(Icons.Filled.Bolt, Icons.Outlined.Bolt)),
        Triple(JarvisTab.TOOLS, stringResource(R.string.nav_tools), Pair(Icons.Filled.Build, Icons.Outlined.Build)),
        Triple(JarvisTab.PRIVACY, stringResource(R.string.nav_privacy), Pair(Icons.Filled.Security, Icons.Outlined.Security))
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (selectedTab) {
                        JarvisTab.ASSISTANT -> AssistantScreen(
                            messages = messages,
                            aiUiState = aiUiState,
                            settings = settings,
                            isListening = isListening,
                            isWakeWordListening = isWakeWordListening,
                            isSpeaking = isSpeaking,
                            partialTranscript = partialTranscript,
                            audioLevel = audioLevel,
                            voiceStatusMessage = voiceStatusMessage,
                            onSendMessage = { viewModel.sendUserCommand(it) },
                            onMicClick = { ensureMicPermissionAndRun { viewModel.startVoiceInput() } },
                            onStopListening = { viewModel.stopVoiceInput() },
                            onCameraClick = { ensureCameraAndCapture() },
                            onReplayVoice = { text, lang -> viewModel.speakMessage(text, lang) },
                            onStopSpeaking = { viewModel.stopSpeaking() },
                            onToggleWakeWord = { enabled ->
                                if (enabled) {
                                    ensureMicPermissionAndRun { viewModel.setWakeWordEnabled(true) }
                                } else {
                                    viewModel.setWakeWordEnabled(false)
                                }
                            },
                            onCycleLanguage = {
                                val entries = VoiceLanguageMode.entries
                                val next = entries[(entries.indexOf(settings.voiceLanguage) + 1) % entries.size]
                                viewModel.setVoiceLanguage(next)
                            },
                            onToggleAutoSpeak = { viewModel.setTtsAutoSpeak(it) },
                            onDismissError = { viewModel.dismissError() }
                        )

                        JarvisTab.AUTOMATE -> AutomationScreen(
                            isSamsungDevice = viewModel.automationEngine.isSamsungDevice(),
                            isSamsungRoutinesAvailable = viewModel.automationEngine.isSamsungRoutinesAvailable(),
                            isVoiceAccessInstalled = viewModel.automationEngine.isVoiceAccessInstalled(),
                            accessibilityConnected = accessibilityConnected,
                            onOpenApp = { app ->
                                viewModel.requestQuickAction("OPEN_APP", target = app, commandLabel = "Open $app")
                            },
                            onDraftWhatsApp = { recipient, message ->
                                viewModel.requestQuickAction(
                                    actionType = "WHATSAPP_DRAFT",
                                    target = recipient,
                                    payload = message,
                                    commandLabel = "WhatsApp to $recipient"
                                )
                            },
                            onRequestPhoneCall = { number ->
                                viewModel.requestQuickAction(
                                    actionType = "PHONE_CALL",
                                    target = number,
                                    commandLabel = "Call $number"
                                )
                            },
                            onLaunchCamera = { ensureCameraAndCapture() },
                            onSearchYoutube = { query ->
                                viewModel.requestQuickAction("YOUTUBE_SEARCH", target = query, commandLabel = "YouTube: $query")
                            },
                            onOpenVoiceAccess = {
                                viewModel.requestQuickAction("VOICE_ACCESS", commandLabel = "Open Voice Access")
                            },
                            onOpenSamsungRoutines = {
                                viewModel.requestQuickAction("SAMSUNG_ROUTINES", commandLabel = "Open Samsung Modes & Routines")
                            },
                            onAccessibilityGlobalAction = { cmd ->
                                viewModel.requestQuickAction("ACCESSIBILITY_ACTION", target = cmd, commandLabel = "Accessibility $cmd")
                            },
                            onOpenAccessibilitySettings = {
                                viewModel.automationEngine.openAccessibilitySettings()
                            }
                        )

                        JarvisTab.TOOLS -> ToolManagerScreen(
                            tools = tools,
                            workflows = workflows,
                            taskHistory = taskHistory,
                            onToggleTool = { tool, enabled -> viewModel.toggleTool(tool, enabled) },
                            onAddTool = { name, desc, trigger, cat, actionType, target, confirm ->
                                viewModel.addTool(name, desc, trigger, cat, actionType, target, confirm)
                            },
                            onDeleteTool = { viewModel.deleteTool(it) },
                            onToggleWorkflow = { wf, enabled -> viewModel.toggleWorkflow(wf, enabled) },
                            onAddWorkflow = { name, desc, trigger, seq ->
                                viewModel.addWorkflow(name, desc, trigger, seq)
                            },
                            onRunWorkflow = { viewModel.runWorkflow(it) },
                            onDeleteWorkflow = { viewModel.deleteWorkflow(it) },
                            onClearHistory = { viewModel.clearTaskHistory() }
                        )

                        JarvisTab.PRIVACY -> PrivacySecurityScreen(
                            settings = settings,
                            memories = memories,
                            accessibilityConnected = accessibilityConnected,
                            voiceAccessInstalled = viewModel.automationEngine.isVoiceAccessInstalled(),
                            onToggleSaveMemory = { viewModel.setSaveMemoryEnabled(it) },
                            onToggleConfirmSensitive = { viewModel.setConfirmSensitiveActions(it) },
                            onToggleFemaleVoice = { viewModel.setFemaleVoiceEnabled(it) },
                            onAddMemory = { viewModel.addMemory(it) },
                            onDeleteMemory = { viewModel.deleteMemory(it) },
                            onClearAllMemories = { viewModel.clearAllMemories() },
                            onRequestPermission = { perm -> genericPermissionLauncher.launch(perm) },
                            onOpenAccessibilitySettings = {
                                viewModel.automationEngine.openAccessibilitySettings()
                            },
                            onOpenAppSettings = {
                                viewModel.automationEngine.openAppPermissionSettings()
                            }
                        )
                    }
                }
            }
        }
    }

    pendingConfirmation?.let { pending ->
        ActionConfirmationDialog(
            pending = pending,
            onConfirm = { editedTarget, editedPayload ->
                viewModel.confirmPendingAction(editedTarget, editedPayload)
            },
            onCancel = { viewModel.cancelPendingAction() }
        )
    }
}

private fun createTempCaptureUri(context: Context): Uri {
    val capturesDir = File(context.cacheDir, "captures").apply { mkdirs() }
    val photoFile = File(capturesDir, "jarvis_capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

private suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val maxDim = 1024
        var sampleSize = 1
        while (boundsOptions.outWidth / sampleSize > maxDim || boundsOptions.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: Exception) {
        null
    }
}
