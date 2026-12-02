package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.automation.AndroidAutomationEngine
import com.example.automation.JarvisAccessibilityService
import com.example.data.local.AiMemoryEntity
import com.example.data.local.AiToolEntity
import com.example.data.local.JarvisDao
import com.example.data.local.JarvisDatabase
import com.example.data.local.JarvisPreferencesRepository
import com.example.data.local.JarvisSettings
import com.example.data.local.TaskHistoryEntity
import com.example.data.local.VoiceLanguageMode
import com.example.data.local.WorkflowEntity
import com.example.data.network.JarvisAiRepository
import com.example.data.network.WebSearchResult
import com.example.data.network.WebSearchService
import com.example.voice.JarvisVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "JarvisViewModel"

enum class JarvisTab {
    ASSISTANT,
    AUTOMATE,
    TOOLS,
    PRIVACY
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Thinking : AiUiState
    data object Streaming : AiUiState
    data class Error(val message: String) : AiUiState
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val language: String = "en",
    val actionBadge: String? = null,
    val webSources: List<WebSearchResult> = emptyList(),
    val isStreaming: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class PendingActionConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val actionType: String,
    val title: String,
    val description: String,
    val target: String,
    val payload: String,
    val originalCommand: String
)

sealed interface JarvisUiEvent {
    data object LaunchCameraCapture : JarvisUiEvent
    data class ToastMessage(val message: String) : JarvisUiEvent
}

class JarvisViewModel(
    private val dao: JarvisDao,
    private val prefsRepo: JarvisPreferencesRepository,
    private val aiRepo: JarvisAiRepository,
    val automationEngine: AndroidAutomationEngine,
    appContext: Context
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(JarvisTab.ASSISTANT)
    val selectedTab: StateFlow<JarvisTab> = _selectedTab.asStateFlow()

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                isUser = false,
                text = "नमस्ते! I am JARVIS VIP 2.0, your bilingual Hindi & English AI assistant. Say \"Hey JARVIS\" or type a command — I can search the web, draft WhatsApp messages, dial calls with your confirmation, analyze photos, or run Samsung Routines.",
                language = "en",
                actionBadge = "GEMINI HTTPS READY"
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingActionConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _uiEvents = MutableSharedFlow<JarvisUiEvent>()
    val uiEvents: SharedFlow<JarvisUiEvent> = _uiEvents.asSharedFlow()

    val settings: StateFlow<JarvisSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JarvisSettings()
    )

    val tools: StateFlow<List<AiToolEntity>> = dao.observeTools().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val workflows: StateFlow<List<WorkflowEntity>> = dao.observeWorkflows().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val memories: StateFlow<List<AiMemoryEntity>> = dao.observeMemories().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val taskHistory: StateFlow<List<TaskHistoryEntity>> = dao.observeTaskHistory().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val accessibilityConnected: StateFlow<Boolean> = JarvisAccessibilityService.isConnected

    val voiceEngine = JarvisVoiceEngine(
        context = appContext,
        scope = viewModelScope,
        onCommandCaptured = { spoken ->
            sendUserCommand(spoken)
        }
    )

    init {
        viewModelScope.launch {
            JarvisDatabase.seedDefaultsIfEmpty(dao)
        }
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.updatePreferences(
                    languageMode = s.voiceLanguage,
                    femaleVoice = s.femaleVoiceEnabled,
                    wakeWord = s.wakeWordEnabled
                )
            }
        }
    }

    fun selectTab(tab: JarvisTab) {
        _selectedTab.value = tab
    }

    fun startVoiceInput() {
        voiceEngine.startPushToTalk()
    }

    fun stopVoiceInput() {
        voiceEngine.stopListening()
    }

    fun speakMessage(text: String, language: String = "en") {
        voiceEngine.speak(text, forceHindi = language == "hi")
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    fun dismissError() {
        if (_aiUiState.value is AiUiState.Error) {
            _aiUiState.value = AiUiState.Idle
        }
    }

    fun sendUserCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        _messages.update { it + ChatMessage(isUser = true, text = text) }
        _aiUiState.value = AiUiState.Thinking

        viewModelScope.launch {
            try {
                val currentSettings = settings.value
                val enabledTools = dao.getEnabledTools()
                val enabledWorkflows = dao.getEnabledWorkflows()
                val savedMemories = if (currentSettings.saveMemoryEnabled) {
                    dao.getAllMemories()
                } else {
                    emptyList()
                }

                val recentDialogue = _messages.value
                    .takeLast(7)
                    .dropLast(1)
                    .map { (if (it.isUser) "User" else "JARVIS") to it.text }

                val decisionResult = aiRepo.routeUserCommand(
                    userMessage = text,
                    languageMode = currentSettings.voiceLanguage,
                    enabledTools = enabledTools,
                    enabledWorkflows = enabledWorkflows,
                    memories = savedMemories,
                    recentDialogue = recentDialogue
                )

                val decision = decisionResult.getOrElse { err ->
                    val errMsg = err.localizedMessage ?: "Unable to reach Gemini AI service."
                    _aiUiState.value = AiUiState.Error(errMsg)
                    _messages.update {
                        it + ChatMessage(
                            isUser = false,
                            text = "Error: $errMsg",
                            actionBadge = "CONNECTION ERROR"
                        )
                    }
                    return@launch
                }

                // Save memory candidate only if user enabled AI Memory
                if (currentSettings.saveMemoryEnabled &&
                    decision.memoryCandidate.isNotBlank() &&
                    decision.memoryCandidate.length > 4
                ) {
                    val existing = dao.getAllMemories()
                    val duplicate = existing.any {
                        it.fact.equals(decision.memoryCandidate, ignoreCase = true)
                    }
                    if (!duplicate) {
                        dao.insertMemory(
                            AiMemoryEntity(
                                fact = decision.memoryCandidate.trim(),
                                category = "Auto-Learned",
                                language = decision.language
                            )
                        )
                    }
                }

                // Handle Web Search with live streaming synthesis
                if (decision.actionType == "WEB_SEARCH") {
                    handleWebSearchCommand(
                        originalPrompt = text,
                        searchQuery = decision.actionTarget.ifBlank { text },
                        language = decision.language,
                        autoSpeak = currentSettings.ttsAutoSpeak
                    )
                    return@launch
                }

                // Append AI reply
                val badge = if (decision.actionType != "NONE") decision.actionType else null
                _messages.update {
                    it + ChatMessage(
                        isUser = false,
                        text = decision.reply,
                        language = decision.language,
                        actionBadge = badge
                    )
                }
                _aiUiState.value = AiUiState.Idle

                if (currentSettings.ttsAutoSpeak) {
                    voiceEngine.speak(decision.reply, forceHindi = decision.language == "hi")
                }

                // Dispatch automation if requested
                if (decision.actionType != "NONE") {
                    dispatchAutomationAction(
                        actionType = decision.actionType,
                        target = decision.actionTarget,
                        payload = decision.actionPayload,
                        modelSuggestedConfirm = decision.requiresConfirmation,
                        originalCommand = text
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "sendUserCommand failed", e)
                val msg = e.localizedMessage ?: "Command processing failed."
                _aiUiState.value = AiUiState.Error(msg)
            }
        }
    }

    private suspend fun handleWebSearchCommand(
        originalPrompt: String,
        searchQuery: String,
        language: String,
        autoSpeak: Boolean
    ) {
        val searchResults = aiRepo.performLiveWebSearch(searchQuery).getOrElse { emptyList() }
        val messageId = UUID.randomUUID().toString()
        _messages.update {
            it + ChatMessage(
                id = messageId,
                isUser = false,
                text = "Searching HTTPS web sources for \"$searchQuery\"...",
                language = language,
                actionBadge = "LIVE WEB SEARCH",
                webSources = searchResults,
                isStreaming = true
            )
        }
        _aiUiState.value = AiUiState.Streaming

        try {
            var finalReply = ""
            aiRepo.streamWebGroundedAnswer(
                userQuery = originalPrompt,
                searchResults = searchResults,
                language = language
            ).collect { partial ->
                finalReply = partial
                _messages.update { list ->
                    list.map { msg ->
                        if (msg.id == messageId) msg.copy(text = partial, isStreaming = true) else msg
                    }
                }
            }

            _messages.update { list ->
                list.map { msg ->
                    if (msg.id == messageId) msg.copy(isStreaming = false) else msg
                }
            }
            _aiUiState.value = AiUiState.Idle

            dao.insertTaskHistory(
                TaskHistoryEntity(
                    toolName = "Live Web Search",
                    commandSummary = searchQuery,
                    status = "Executed",
                    details = "Fetched ${searchResults.size} HTTPS web snippets."
                )
            )

            if (autoSpeak && finalReply.isNotBlank()) {
                voiceEngine.speak(finalReply, forceHindi = language == "hi")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Web search streaming error", e)
            val errMsg = e.localizedMessage ?: "Web search failed."
            _messages.update { list ->
                list.map { msg ->
                    if (msg.id == messageId) {
                        msg.copy(text = "Search error: $errMsg", isStreaming = false)
                    } else {
                        msg
                    }
                }
            }
            _aiUiState.value = AiUiState.Error(errMsg)
        }
    }

    fun analyzePhotoWithGemini(bitmap: Bitmap, userNote: String = "") {
        _messages.update {
            it + ChatMessage(
                isUser = true,
                text = if (userNote.isBlank()) "Analyze captured camera photo" else "Photo: $userNote"
            )
        }
        _aiUiState.value = AiUiState.Thinking

        viewModelScope.launch {
            try {
                val langMode = settings.value.voiceLanguage
                val result = aiRepo.analyzeCapturedPhoto(bitmap, userNote, langMode)
                result.onSuccess { analysis ->
                    _messages.update {
                        it + ChatMessage(
                            isUser = false,
                            text = analysis,
                            actionBadge = "GEMINI VISION"
                        )
                    }
                    _aiUiState.value = AiUiState.Idle
                    dao.insertTaskHistory(
                        TaskHistoryEntity(
                            toolName = "Camera & Gemini Vision",
                            commandSummary = userNote.ifBlank { "Captured Photo Analysis" },
                            status = "Executed",
                            details = analysis.take(120)
                        )
                    )
                    if (settings.value.ttsAutoSpeak) {
                        voiceEngine.speak(analysis)
                    }
                }.onFailure { err ->
                    val errMsg = err.localizedMessage ?: "Vision analysis failed."
                    _aiUiState.value = AiUiState.Error(errMsg)
                    _messages.update {
                        it + ChatMessage(
                            isUser = false,
                            text = "Vision Error: $errMsg",
                            actionBadge = "VISION ERROR"
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun requestQuickAction(
        actionType: String,
        target: String = "",
        payload: String = "",
        commandLabel: String = ""
    ) {
        viewModelScope.launch {
            dispatchAutomationAction(
                actionType = actionType,
                target = target,
                payload = payload,
                modelSuggestedConfirm = actionType in setOf(
                    "WHATSAPP_DRAFT",
                    "PHONE_CALL",
                    "ACCESSIBILITY_ACTION"
                ),
                originalCommand = commandLabel.ifBlank { "$actionType: $target" }
            )
        }
    }

    private suspend fun dispatchAutomationAction(
        actionType: String,
        target: String,
        payload: String,
        modelSuggestedConfirm: Boolean,
        originalCommand: String
    ) {
        val currentTools = dao.getEnabledTools()
        val matchedTool = currentTools.firstOrNull {
            it.actionType == actionType &&
                (actionType != "CUSTOM_TOOL" || originalCommand.contains(it.triggerPhrase, ignoreCase = true))
        }
        if (matchedTool != null && !matchedTool.isEnabled) {
            dao.insertTaskHistory(
                TaskHistoryEntity(
                    toolName = matchedTool.name,
                    commandSummary = originalCommand,
                    status = "Blocked",
                    details = "Tool is disabled in Tool Manager."
                )
            )
            return
        }

        val mustConfirm = settings.value.confirmSensitiveActions && (
            modelSuggestedConfirm ||
                matchedTool?.requiresConfirmation == true ||
                actionType in setOf("WHATSAPP_DRAFT", "PHONE_CALL", "ACCESSIBILITY_ACTION")
            )

        if (mustConfirm) {
            val title = when (actionType) {
                "WHATSAPP_DRAFT" -> "Confirm WhatsApp Message Draft"
                "PHONE_CALL" -> "Confirm Phone Call"
                "ACCESSIBILITY_ACTION" -> "Confirm Accessibility Action"
                else -> "Confirm Sensitive Action"
            }
            val desc = when (actionType) {
                "WHATSAPP_DRAFT" -> "Review recipient and message before opening WhatsApp."
                "PHONE_CALL" -> "Verify the phone number before initiating the call."
                "ACCESSIBILITY_ACTION" -> "Allow JARVIS Accessibility Service to perform '$target'."
                else -> "Confirm execution of ${matchedTool?.name ?: actionType}."
            }
            _pendingConfirmation.value = PendingActionConfirmation(
                toolName = matchedTool?.name ?: actionType,
                actionType = actionType,
                title = title,
                description = desc,
                target = target,
                payload = payload,
                originalCommand = originalCommand
            )
            return
        }

        executeVerifiedAction(
            toolName = matchedTool?.name ?: actionType,
            actionType = actionType,
            target = target,
            payload = payload,
            originalCommand = originalCommand,
            wasConfirmed = false
        )
    }

    fun confirmPendingAction(editedTarget: String, editedPayload: String) {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            executeVerifiedAction(
                toolName = pending.toolName,
                actionType = pending.actionType,
                target = editedTarget,
                payload = editedPayload,
                originalCommand = pending.originalCommand,
                wasConfirmed = true
            )
        }
    }

    fun cancelPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            dao.insertTaskHistory(
                TaskHistoryEntity(
                    toolName = pending.toolName,
                    commandSummary = pending.originalCommand,
                    status = "Cancelled",
                    details = "User cancelled sensitive action."
                )
            )
            _uiEvents.emit(JarvisUiEvent.ToastMessage("${pending.toolName} cancelled."))
        }
    }

    private suspend fun executeVerifiedAction(
        toolName: String,
        actionType: String,
        target: String,
        payload: String,
        originalCommand: String,
        wasConfirmed: Boolean
    ) {
        var success = true
        var resultMessage = ""

        when (actionType) {
            "OPEN_APP" -> {
                val res = automationEngine.openInstalledApp(target)
                success = res.success
                resultMessage = res.message
            }
            "WHATSAPP_DRAFT" -> {
                val messageBody = payload.ifBlank { target }
                val recipient = if (payload.isBlank()) "" else target
                val res = automationEngine.draftWhatsAppMessage(recipient, messageBody)
                success = res.success
                resultMessage = res.message
            }
            "PHONE_CALL" -> {
                val res = automationEngine.placePhoneCall(target)
                success = res.success
                resultMessage = res.message
            }
            "OPEN_CAMERA" -> {
                _uiEvents.emit(JarvisUiEvent.LaunchCameraCapture)
                resultMessage = "Opened Camera capture for Gemini Vision."
            }
            "YOUTUBE_SEARCH" -> {
                val res = automationEngine.openYoutubeSearch(target.ifBlank { payload })
                success = res.success
                resultMessage = res.message
            }
            "ACCESSIBILITY_ACTION" -> {
                val (ok, msg) = JarvisAccessibilityService.executeAction(target)
                success = ok
                resultMessage = msg
                if (!ok) {
                    automationEngine.openAccessibilitySettings(msg)
                }
            }
            "VOICE_ACCESS" -> {
                val res = automationEngine.openVoiceAccess()
                success = res.success
                resultMessage = res.message
            }
            "SAMSUNG_ROUTINES" -> {
                val res = automationEngine.openSamsungModesAndRoutines()
                success = res.success
                resultMessage = res.message
            }
            "RUN_WORKFLOW" -> {
                val wf = dao.getEnabledWorkflows().firstOrNull {
                    it.name.equals(target, ignoreCase = true) ||
                        target.contains(it.name, ignoreCase = true)
                }
                if (wf != null) {
                    runWorkflow(wf)
                    return
                } else {
                    success = false
                    resultMessage = "No matching enabled workflow found for '$target'."
                }
            }
            "CUSTOM_TOOL" -> {
                val res = if (target.startsWith("https://", ignoreCase = true)) {
                    automationEngine.openBrowserSearch(target)
                } else if (target.isNotBlank()) {
                    automationEngine.openInstalledApp(target)
                } else {
                    null
                }
                if (res != null) {
                    success = res.success
                    resultMessage = res.message
                } else {
                    resultMessage = "Custom AI tool executed via Gemini."
                }
            }
            else -> {
                resultMessage = "Completed $actionType."
            }
        }

        val status = when {
            !success -> "Failed"
            wasConfirmed -> "Confirmed"
            else -> "Executed"
        }

        dao.insertTaskHistory(
            TaskHistoryEntity(
                toolName = toolName,
                commandSummary = originalCommand,
                status = status,
                details = resultMessage
            )
        )
        _uiEvents.emit(JarvisUiEvent.ToastMessage(resultMessage))
    }

    // Tool Manager Actions
    fun addTool(
        name: String,
        description: String,
        triggerPhrase: String,
        category: String,
        actionType: String,
        actionTarget: String,
        requiresConfirmation: Boolean
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.insertTool(
                AiToolEntity(
                    name = name.trim(),
                    description = description.trim().ifEmpty { "Custom AI tool for $name" },
                    triggerPhrase = triggerPhrase.trim().ifEmpty { name.trim() },
                    category = category.trim().ifEmpty { "Custom" },
                    actionType = actionType,
                    actionTarget = actionTarget.trim(),
                    isEnabled = true,
                    requiresConfirmation = requiresConfirmation,
                    isBuiltIn = false
                )
            )
            _uiEvents.emit(JarvisUiEvent.ToastMessage("Added tool '$name' to Gemini Tool Manager."))
        }
    }

    fun toggleTool(tool: AiToolEntity, enabled: Boolean) {
        viewModelScope.launch {
            dao.setToolEnabled(tool.id, enabled)
        }
    }

    fun deleteTool(tool: AiToolEntity) {
        viewModelScope.launch {
            dao.deleteToolById(tool.id)
            _uiEvents.emit(JarvisUiEvent.ToastMessage("Removed tool '${tool.name}'."))
        }
    }

    fun addWorkflow(
        name: String,
        description: String,
        triggerPhrase: String,
        actionSequence: String
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            dao.insertWorkflow(
                WorkflowEntity(
                    name = name.trim(),
                    description = description.trim().ifEmpty { "Custom automation workflow" },
                    triggerPhrase = triggerPhrase.trim().ifEmpty { name.trim() },
                    stepsSummary = actionSequence.replace("|", " -> "),
                    actionSequence = actionSequence.trim(),
                    isEnabled = true
                )
            )
            _uiEvents.emit(JarvisUiEvent.ToastMessage("Workflow '$name' created."))
        }
    }

    fun toggleWorkflow(workflow: WorkflowEntity, enabled: Boolean) {
        viewModelScope.launch {
            dao.setWorkflowEnabled(workflow.id, enabled)
        }
    }

    fun deleteWorkflow(workflow: WorkflowEntity) {
        viewModelScope.launch {
            dao.deleteWorkflowById(workflow.id)
        }
    }

    fun runWorkflow(workflow: WorkflowEntity) {
        viewModelScope.launch {
            _selectedTab.value = JarvisTab.ASSISTANT
            val steps = workflow.actionSequence.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            for (step in steps) {
                val parts = step.split(":", limit = 2)
                val cmd = parts[0].uppercase().trim()
                val arg = parts.getOrElse(1) { "" }.trim()
                when (cmd) {
                    "WEB_SEARCH" -> handleWebSearchCommand(
                        originalPrompt = arg.ifBlank { workflow.name },
                        searchQuery = arg.ifBlank { workflow.name },
                        language = if (settings.value.voiceLanguage == VoiceLanguageMode.HINDI) "hi" else "en",
                        autoSpeak = settings.value.ttsAutoSpeak
                    )
                    "AI_PROMPT" -> sendUserCommand(arg.ifBlank { workflow.description })
                    "YOUTUBE_SEARCH" -> automationEngine.openYoutubeSearch(arg)
                    "SAMSUNG_ROUTINES" -> automationEngine.openSamsungModesAndRoutines()
                    "OPEN_APP" -> automationEngine.openInstalledApp(arg)
                    "VOICE_ACCESS" -> automationEngine.openVoiceAccess()
                }
            }
            dao.insertTaskHistory(
                TaskHistoryEntity(
                    toolName = "Workflow: ${workflow.name}",
                    commandSummary = workflow.triggerPhrase,
                    status = "Executed",
                    details = "Ran ${steps.size} workflow steps."
                )
            )
        }
    }

    fun clearTaskHistory() {
        viewModelScope.launch {
            dao.clearTaskHistory()
            _uiEvents.emit(JarvisUiEvent.ToastMessage("Automation task history cleared."))
        }
    }

    // Privacy & Memory Actions
    fun addMemory(fact: String, category: String = "Manual") {
        if (fact.isBlank()) return
        viewModelScope.launch {
            dao.insertMemory(
                AiMemoryEntity(
                    fact = fact.trim(),
                    category = category,
                    language = if (fact.any { it in '\u0900'..'\u097F' }) "hi" else "en"
                )
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            dao.deleteMemoryById(id)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            dao.clearAllMemories()
            _uiEvents.emit(JarvisUiEvent.ToastMessage("All saved AI memories wiped."))
        }
    }

    fun setVoiceLanguage(mode: VoiceLanguageMode) {
        viewModelScope.launch { prefsRepo.setVoiceLanguage(mode) }
    }

    fun setTtsAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setTtsAutoSpeak(enabled)
            if (!enabled) voiceEngine.stopSpeaking()
        }
    }

    fun setFemaleVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setFemaleVoiceEnabled(enabled) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setWakeWordEnabled(enabled) }
    }

    fun setSaveMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSaveMemoryEnabled(enabled) }
    }

    fun setConfirmSensitiveActions(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setConfirmSensitiveActions(enabled) }
    }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory {
            val appCtx = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val db = JarvisDatabase.getInstance(appCtx)
                    val prefs = JarvisPreferencesRepository(appCtx)
                    val webSearch = WebSearchService()
                    val aiRepo = JarvisAiRepository(webSearch)
                    val automation = AndroidAutomationEngine(appCtx)
                    return JarvisViewModel(
                        dao = db.jarvisDao(),
                        prefsRepo = prefs,
                        aiRepo = aiRepo,
                        automationEngine = automation,
                        appContext = appCtx
                    ) as T
                }
            }
        }
    }
}
