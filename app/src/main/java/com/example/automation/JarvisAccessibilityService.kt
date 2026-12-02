package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Privacy-by-design: JARVIS does not read or store screen content or keystrokes.
    }

    override fun onInterrupt() {
        // No continuous background tasks to interrupt.
    }

    override fun onDestroy() {
        _isConnected.value = false
        instanceRef = null
        super.onDestroy()
    }

    companion object {
        private var instanceRef: WeakReference<JarvisAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun executeAction(command: String): Pair<Boolean, String> {
            val service = instanceRef?.get()
                ?: return false to "Accessibility Service is not enabled yet. Enable 'JARVIS VIP 2.0 Navigation Assist' in Android Accessibility Settings."

            val action = when (command.uppercase().trim()) {
                "HOME" -> GLOBAL_ACTION_HOME
                "BACK" -> GLOBAL_ACTION_BACK
                "RECENTS" -> GLOBAL_ACTION_RECENTS
                "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
                "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
                "SCREENSHOT" -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        GLOBAL_ACTION_TAKE_SCREENSHOT
                    } else {
                        return false to "Screenshot global action requires Android 9+."
                    }
                }
                else -> GLOBAL_ACTION_HOME
            }

            val success = service.performGlobalAction(action)
            return if (success) {
                true to "Executed Accessibility action: $command"
            } else {
                false to "Device rejected Accessibility action: $command"
            }
        }
    }
}
