package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AiMemoryEntity::class,
        AiToolEntity::class,
        WorkflowEntity::class,
        TaskHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun jarvisDao(): JarvisDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_vip_2_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }

        suspend fun seedDefaultsIfEmpty(dao: JarvisDao) {
            if (dao.countTools() == 0) {
                dao.insertTools(
                    listOf(
                        AiToolEntity(
                            name = "App Launcher",
                            description = "Launch installed Android & Samsung apps by voice or text.",
                            triggerPhrase = "Open WhatsApp / Chrome / Settings",
                            category = "System",
                            actionType = "OPEN_APP",
                            actionTarget = "dynamic",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "WhatsApp Drafter",
                            description = "Draft bilingual WhatsApp messages with mandatory confirmation before sending.",
                            triggerPhrase = "Send WhatsApp to ...",
                            category = "Messaging",
                            actionType = "WHATSAPP_DRAFT",
                            actionTarget = "com.whatsapp",
                            isEnabled = true,
                            requiresConfirmation = true,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Secure Phone Dialer",
                            description = "Initiate calls only after explicit user confirmation.",
                            triggerPhrase = "Call ...",
                            category = "Communication",
                            actionType = "PHONE_CALL",
                            actionTarget = "telephony",
                            isEnabled = true,
                            requiresConfirmation = true,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Camera & Gemini Vision",
                            description = "Open camera, capture photo, and analyze objects or Hindi/English text.",
                            triggerPhrase = "Open camera / Analyze photo",
                            category = "Vision",
                            actionType = "OPEN_CAMERA",
                            actionTarget = "camera",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "YouTube Voice Search",
                            description = "Search videos and music directly in YouTube.",
                            triggerPhrase = "Search YouTube for ...",
                            category = "Media",
                            actionType = "YOUTUBE_SEARCH",
                            actionTarget = "com.google.android.youtube",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Live Web Search",
                            description = "Query HTTPS web knowledge endpoints and synthesize answers with Gemini.",
                            triggerPhrase = "Search internet / Google ...",
                            category = "Knowledge",
                            actionType = "WEB_SEARCH",
                            actionTarget = "https_search",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Samsung Modes & Routines",
                            description = "Launch Samsung One UI Modes and Routines automation panel.",
                            triggerPhrase = "Open Samsung routines",
                            category = "Samsung One UI",
                            actionType = "SAMSUNG_ROUTINES",
                            actionTarget = "com.samsung.android.app.routines",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Accessibility Nav Assist",
                            description = "Execute Home, Back, Recents, Notifications, or Screenshot via Accessibility Service.",
                            triggerPhrase = "Take screenshot / Go home / Show notifications",
                            category = "Accessibility",
                            actionType = "ACCESSIBILITY_ACTION",
                            actionTarget = "accessibility",
                            isEnabled = true,
                            requiresConfirmation = true,
                            isBuiltIn = true
                        ),
                        AiToolEntity(
                            name = "Android Voice Access",
                            description = "Launch or configure Google Voice Access hands-free control.",
                            triggerPhrase = "Open Voice Access",
                            category = "Accessibility",
                            actionType = "VOICE_ACCESS",
                            actionTarget = "com.google.android.apps.accessibility.voiceaccess",
                            isEnabled = true,
                            requiresConfirmation = false,
                            isBuiltIn = true
                        )
                    )
                )
            }

            if (dao.countWorkflows() == 0) {
                dao.insertWorkflows(
                    listOf(
                        WorkflowEntity(
                            name = "Morning VIP Briefing",
                            description = "Speaks bilingual greeting, fetches live headlines summary, and opens Samsung Routines.",
                            triggerPhrase = "Start morning briefing",
                            stepsSummary = "1. Live Web Summary -> 2. Bilingual Voice Briefing -> 3. Samsung Routines",
                            actionSequence = "WEB_SEARCH:today top world technology news|SAMSUNG_ROUTINES",
                            isEnabled = true
                        ),
                        WorkflowEntity(
                            name = "Focus & Study Shield",
                            description = "Prepares focus posture and launches Samsung Modes & Routines for Do Not Disturb.",
                            triggerPhrase = "Activate focus shield",
                            stepsSummary = "1. AI Focus Prompt -> 2. Samsung Modes & Routines",
                            actionSequence = "AI_PROMPT:Give a crisp 2-sentence Hindi and English focus boost|SAMSUNG_ROUTINES",
                            isEnabled = true
                        ),
                        WorkflowEntity(
                            name = "Quick YouTube Music Mix",
                            description = "Searches calming lo-fi focus music directly on YouTube.",
                            triggerPhrase = "Play study music",
                            stepsSummary = "1. YouTube Search: lofi focus beats",
                            actionSequence = "YOUTUBE_SEARCH:lofi focus study music",
                            isEnabled = true
                        )
                    )
                )
            }
        }
    }
}
