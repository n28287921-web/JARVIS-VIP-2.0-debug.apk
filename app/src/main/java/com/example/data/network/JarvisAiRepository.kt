package com.example.data.network

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.AiMemoryEntity
import com.example.data.local.AiToolEntity
import com.example.data.local.VoiceLanguageMode
import com.example.data.local.WorkflowEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "JarvisAiRepository"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

data class JarvisBrainDecision(
    val reply: String,
    val language: String,
    val actionType: String,
    val actionTarget: String,
    val actionPayload: String,
    val requiresConfirmation: Boolean,
    val memoryCandidate: String
)

class JarvisAiRepository(
    private val webSearchService: WebSearchService
) {

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Helpful, concise response as JARVIS VIP 2.0 female assistant in English or Hindi matching the user's language."
            ),
            "language" to Schema.enumeration(
                values = listOf("en", "hi"),
                description = "Primary language of the reply: 'hi' for Hindi/Hinglish or 'en' for English."
            ),
            "actionType" to Schema.enumeration(
                values = listOf(
                    "NONE",
                    "WEB_SEARCH",
                    "OPEN_APP",
                    "WHATSAPP_DRAFT",
                    "PHONE_CALL",
                    "OPEN_CAMERA",
                    "YOUTUBE_SEARCH",
                    "ACCESSIBILITY_ACTION",
                    "VOICE_ACCESS",
                    "SAMSUNG_ROUTINES",
                    "RUN_WORKFLOW",
                    "CUSTOM_TOOL"
                ),
                description = "Android automation or search action to trigger if requested."
            ),
            "actionTarget" to Schema.string(
                description = "Target for actionType: app name, phone number/contact, search query, workflow name, or accessibility command (HOME, BACK, RECENTS, NOTIFICATIONS, SCREENSHOT)."
            ),
            "actionPayload" to Schema.string(
                description = "Extra payload such as drafted WhatsApp message text or custom tool parameters. Empty string if unused."
            ),
            "requiresConfirmation" to Schema.boolean(
                description = "True for sensitive actions like WHATSAPP_DRAFT, PHONE_CALL, ACCESSIBILITY_ACTION, or sensitive custom tools."
            ),
            "memoryCandidate" to Schema.string(
                description = "Short 1-sentence fact worth remembering about the user (e.g. name, preference), or empty string if none."
            )
        ),
        optionalProperties = listOf("actionPayload", "memoryCandidate")
    )

    private val routerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.3f
                responseMimeType = "application/json"
                responseSchema = decisionSchema
            }
        )
    }

    private val streamingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.55f
            }
        )
    }

    suspend fun routeUserCommand(
        userMessage: String,
        languageMode: VoiceLanguageMode,
        enabledTools: List<AiToolEntity>,
        enabledWorkflows: List<WorkflowEntity>,
        memories: List<AiMemoryEntity>,
        recentDialogue: List<Pair<String, String>>
    ): Result<JarvisBrainDecision> {
        return try {
            val toolsSummary = if (enabledTools.isEmpty()) {
                "No tools enabled."
            } else {
                enabledTools.joinToString("\n") {
                    "- ${it.name} [${it.actionType}] (trigger: '${it.triggerPhrase}', confirm=${it.requiresConfirmation}): ${it.description}"
                }
            }

            val workflowsSummary = if (enabledWorkflows.isEmpty()) {
                "No custom workflows enabled."
            } else {
                enabledWorkflows.joinToString("\n") {
                    "- Workflow '${it.name}' (trigger: '${it.triggerPhrase}'): ${it.description}"
                }
            }

            val memoryBlock = if (memories.isEmpty()) {
                "None saved."
            } else {
                memories.take(12).joinToString("\n") { "- ${it.fact}" }
            }

            val historyBlock = if (recentDialogue.isEmpty()) {
                "None."
            } else {
                recentDialogue.takeLast(6).joinToString("\n") { (role, msg) -> "$role: $msg" }
            }

            val langInstruction = when (languageMode) {
                VoiceLanguageMode.HINDI -> "Respond in natural, polite Hindi (Devanagari script) as a female AI assistant."
                VoiceLanguageMode.ENGLISH -> "Respond in crisp, futuristic English as a female AI assistant."
                VoiceLanguageMode.AUTO -> "Match the user's language automatically: respond in natural Hindi (Devanagari) if the user writes/speaks Hindi or Hinglish, otherwise English."
            }

            val systemPrompt = """
You are JARVIS VIP 2.0, an intelligent female bilingual (Hindi + English) Android AI assistant running on a Samsung Galaxy device.
$langInstruction

SECURITY & TOOL RULES:
1. Only select an actionType that corresponds to an ENABLED tool or workflow below. If the needed tool is disabled or irrelevant, use actionType = "NONE" and explain politely.
2. For WHATSAPP_DRAFT, PHONE_CALL, or ACCESSIBILITY_ACTION, ALWAYS set requiresConfirmation = true.
3. For current news, facts, weather concepts, or "search / google / internet / ढूंढो" queries, use actionType = "WEB_SEARCH" with actionTarget set to a clean search query.
4. For YouTube requests ("play on YouTube", "YouTube search"), use actionType = "YOUTUBE_SEARCH".
5. For Samsung Modes & Routines, use actionType = "SAMSUNG_ROUTINES".
6. For opening installed apps (e.g., Chrome, Settings, Maps, Gallery, Notes, WhatsApp, YouTube), use actionType = "OPEN_APP" with actionTarget = app name.
7. For camera/photo capture requests, use actionType = "OPEN_CAMERA".
8. Keep replies concise (2-4 sentences) so voice playback sounds natural.

ENABLED TOOLS:
$toolsSummary

ENABLED WORKFLOWS:
$workflowsSummary

USER SAVED MEMORY:
$memoryBlock

RECENT CONVERSATION:
$historyBlock

USER MESSAGE:
$userMessage
            """.trimIndent()

            val response = withTimeout(AI_TIMEOUT_MS) {
                routerModel.generateContent(systemPrompt)
            }
            val rawJson = response.text ?: throw IllegalStateException("Gemini returned an empty response.")
            val json = JSONObject(rawJson)

            val decision = JarvisBrainDecision(
                reply = json.optString("reply", "I am ready to assist you."),
                language = json.optString("language", "en"),
                actionType = json.optString("actionType", "NONE"),
                actionTarget = json.optString("actionTarget", ""),
                actionPayload = json.optString("actionPayload", ""),
                requiresConfirmation = json.optBoolean("requiresConfirmation", false),
                memoryCandidate = json.optString("memoryCandidate", "")
            )
            Result.success(decision)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini command routing timed out", e)
            Result.failure(Exception("JARVIS request timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini command routing failed", e)
            Result.failure(e)
        }
    }

    fun streamWebGroundedAnswer(
        userQuery: String,
        searchResults: List<WebSearchResult>,
        language: String
    ): Flow<String> = flow {
        val contextSnippets = if (searchResults.isEmpty()) {
            "No live snippets returned from DuckDuckGo/Wikipedia; answer carefully from verified knowledge and note that live snippets were unavailable."
        } else {
            searchResults.joinToString("\n\n") {
                "Source: ${it.sourceTitle} (${it.sourceUrl})\n${it.summary}"
            }
        }

        val langPrompt = if (language == "hi") {
            "Answer in natural Hindi (Devanagari script) as JARVIS VIP 2.0 female assistant."
        } else {
            "Answer clearly in English as JARVIS VIP 2.0 female assistant."
        }

        val prompt = """
$langPrompt
Synthesize a concise, accurate answer for the user using the live HTTPS web search findings below.

USER QUERY: $userQuery

LIVE WEB FINDINGS:
$contextSnippets
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(AI_TIMEOUT_MS) {
                streamingModel.generateContentStream(prompt).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("Gemini returned an empty web-grounded response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming web answer timed out", e)
            throw Exception("Web synthesis timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming web answer failed", e)
            throw e
        }
    }

    suspend fun performLiveWebSearch(query: String): Result<List<WebSearchResult>> {
        return webSearchService.searchWeb(query)
    }

    suspend fun analyzeCapturedPhoto(
        bitmap: Bitmap,
        promptText: String,
        languageMode: VoiceLanguageMode
    ): Result<String> {
        return try {
            val langNote = when (languageMode) {
                VoiceLanguageMode.HINDI -> "Respond in natural Hindi (Devanagari)."
                VoiceLanguageMode.ENGLISH -> "Respond in clear English."
                VoiceLanguageMode.AUTO -> "Respond in the same language as the prompt (Hindi or English)."
            }
            val effectivePrompt = if (promptText.isBlank()) {
                "Analyze this captured photo in detail, read any visible text, and summarize key insights. $langNote"
            } else {
                "$promptText\n$langNote"
            }

            val response = withTimeout(AI_TIMEOUT_MS) {
                streamingModel.generateContent(
                    content {
                        image(bitmap)
                        text(effectivePrompt)
                    }
                )
            }
            val text = response.text
            if (text.isNullOrBlank()) {
                Result.failure(IllegalStateException("Gemini Vision returned an empty response."))
            } else {
                Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision analysis timed out", e)
            Result.failure(Exception("Vision analysis timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision analysis failed", e)
            Result.failure(e)
        }
    }
}
