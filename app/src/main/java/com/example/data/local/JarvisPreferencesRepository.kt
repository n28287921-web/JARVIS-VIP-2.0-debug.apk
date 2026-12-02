package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jarvis_vip_preferences"
)

enum class VoiceLanguageMode(val label: String, val localeTag: String) {
    AUTO("Auto HI/EN", "en-IN"),
    HINDI("हिन्दी (HI)", "hi-IN"),
    ENGLISH("English (EN)", "en-IN")
}

data class JarvisSettings(
    val voiceLanguage: VoiceLanguageMode = VoiceLanguageMode.AUTO,
    val ttsAutoSpeak: Boolean = true,
    val femaleVoiceEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val saveMemoryEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true
)

class JarvisPreferencesRepository(private val context: Context) {

    private object Keys {
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val TTS_AUTO_SPEAK = booleanPreferencesKey("tts_auto_speak")
        val FEMALE_VOICE = booleanPreferencesKey("female_voice")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val SAVE_MEMORY = booleanPreferencesKey("save_memory_enabled")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive_actions")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        val langName = prefs[Keys.VOICE_LANGUAGE] ?: VoiceLanguageMode.AUTO.name
        val langMode = VoiceLanguageMode.entries.firstOrNull { it.name == langName }
            ?: VoiceLanguageMode.AUTO
        JarvisSettings(
            voiceLanguage = langMode,
            ttsAutoSpeak = prefs[Keys.TTS_AUTO_SPEAK] ?: true,
            femaleVoiceEnabled = prefs[Keys.FEMALE_VOICE] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            saveMemoryEnabled = prefs[Keys.SAVE_MEMORY] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true
        )
    }

    suspend fun setVoiceLanguage(mode: VoiceLanguageMode) {
        context.jarvisDataStore.edit { it[Keys.VOICE_LANGUAGE] = mode.name }
    }

    suspend fun setTtsAutoSpeak(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.TTS_AUTO_SPEAK] = enabled }
    }

    suspend fun setFemaleVoiceEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.FEMALE_VOICE] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setSaveMemoryEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SAVE_MEMORY] = enabled }
    }

    suspend fun setConfirmSensitiveActions(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_SENSITIVE] = enabled }
    }
}
