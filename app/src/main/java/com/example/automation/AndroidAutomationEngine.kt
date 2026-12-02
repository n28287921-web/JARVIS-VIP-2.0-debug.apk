package com.example.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import java.net.URLEncoder

private const val TAG = "AndroidAutomationEngine"

data class AutomationExecutionResult(
    val success: Boolean,
    val message: String
)

class AndroidAutomationEngine(private val context: Context) {

    private val knownAppPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "voice access" to "com.google.android.apps.accessibility.voiceaccess",
        "samsung routines" to "com.samsung.android.app.routines",
        "modes and routines" to "com.samsung.android.app.routines",
        "bixby routines" to "com.samsung.android.app.bixbyroutines",
        "samsung notes" to "com.samsung.android.app.notes",
        "camera" to "com.sec.android.app.camera",
        "settings" to "SETTINGS_SPECIAL",
        "calculator" to "com.sec.android.app.popupcalculator",
        "clock" to "com.sec.android.app.clockpackage",
        "calendar" to "com.samsung.android.calendar"
    )

    fun isSamsungDevice(): Boolean {
        return Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isVoiceAccessInstalled(): Boolean {
        return isPackageInstalled("com.google.android.apps.accessibility.voiceaccess")
    }

    fun isSamsungRoutinesAvailable(): Boolean {
        return isPackageInstalled("com.samsung.android.app.routines") ||
            isPackageInstalled("com.samsung.android.app.bixbyroutines")
    }

    fun openInstalledApp(appNameOrPackage: String): AutomationExecutionResult {
        val cleaned = appNameOrPackage.trim().lowercase()
        if (cleaned.isEmpty()) {
            return AutomationExecutionResult(false, "No application name specified.")
        }

        if (cleaned == "settings" || cleaned.contains("setting")) {
            return launchIntentSafe(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                "Opened Android Settings."
            )
        }

        // 1. Direct alias map lookup
        val aliasPkg = knownAppPackages.entries.firstOrNull { cleaned.contains(it.key) }?.value
        if (aliasPkg != null && aliasPkg != "SETTINGS_SPECIAL") {
            val launch = context.packageManager.getLaunchIntentForPackage(aliasPkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntentSafe(launch, "Opened $appNameOrPackage.")
            }
        }

        // 2. Dynamic launcher query across visible apps
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val activities = context.packageManager.queryIntentActivities(mainIntent, 0)
        val matched = activities.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(context.packageManager).toString().lowercase()
            val pkg = resolveInfo.activityInfo.packageName.lowercase()
            label.contains(cleaned) || pkg.contains(cleaned)
        }

        if (matched != null) {
            val pkg = matched.activityInfo.packageName
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val label = matched.loadLabel(context.packageManager).toString()
                return launchIntentSafe(launch, "Launched $label.")
            }
        }

        return AutomationExecutionResult(
            false,
            "Could not find '$appNameOrPackage' installed on this device."
        )
    }

    fun draftWhatsAppMessage(recipient: String, message: String): AutomationExecutionResult {
        val encodedText = URLEncoder.encode(message, "UTF-8")
        val digitsOnly = recipient.filter { it.isDigit() || it == '+' }.trim()

        // If a phone number was supplied, use wa.me deep link directly
        if (digitsOnly.length >= 7) {
            val cleanNumber = digitsOnly.removePrefix("+")
            val waUri = Uri.parse("https://wa.me/$cleanNumber?text=$encodedText")
            val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (isPackageInstalled("com.whatsapp")) {
                    setPackage("com.whatsapp")
                }
            }
            return launchIntentSafe(
                intent,
                "Drafted WhatsApp message to $recipient. Review & tap Send inside WhatsApp."
            )
        }

        // Otherwise draft via WhatsApp SEND chooser so user picks the contact
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isPackageInstalled("com.whatsapp")) {
                setPackage("com.whatsapp")
            }
        }
        return launchIntentSafe(
            sendIntent,
            "Opened WhatsApp draft with your message${if (recipient.isNotBlank()) " for $recipient" else ""}."
        )
    }

    fun placePhoneCall(phoneNumber: String): AutomationExecutionResult {
        val sanitized = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (sanitized.isBlank()) {
            val dialFallback = Intent(Intent.ACTION_DIAL).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return launchIntentSafe(dialFallback, "Opened Phone Dialer (no specific number provided).")
        }

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = if (hasCallPermission) {
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$sanitized"))
        } else {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized"))
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val mode = if (hasCallPermission) "Calling" else "Prepared dialer for"
        return launchIntentSafe(intent, "$mode $sanitized.")
    }

    fun openYoutubeSearch(query: String): AutomationExecutionResult {
        val cleanQuery = query.trim()
        if (isPackageInstalled("com.google.android.youtube") && cleanQuery.isNotEmpty()) {
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", cleanQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val result = launchIntentSafe(ytIntent, "Searching YouTube for '$cleanQuery'.")
            if (result.success) return result
        }

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val webUri = if (cleanQuery.isNotEmpty()) {
            "https://www.youtube.com/results?search_query=$encoded"
        } else {
            "https://www.youtube.com"
        }
        return launchIntentSafe(
            Intent(Intent.ACTION_VIEW, Uri.parse(webUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Opened YouTube for '$cleanQuery'."
        )
    }

    fun openBrowserSearch(query: String): AutomationExecutionResult {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=$encoded")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntentSafe(intent, "Opened HTTPS web search for '$query'.")
    }

    fun openVoiceAccess(): AutomationExecutionResult {
        val pkg = "com.google.android.apps.accessibility.voiceaccess"
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)
        return if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchIntentSafe(launch, "Opened Google Voice Access.")
        } else {
            openAccessibilitySettings(
                "Voice Access is not installed. Opened Accessibility Settings (you can also install Google Voice Access)."
            )
        }
    }

    fun openSamsungModesAndRoutines(): AutomationExecutionResult {
        val packages = listOf(
            "com.samsung.android.app.routines",
            "com.samsung.android.app.bixbyroutines"
        )
        for (pkg in packages) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntentSafe(launch, "Opened Samsung Modes & Routines.")
            }
        }
        return launchIntentSafe(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Samsung Modes & Routines package not found on this build; opened device Settings."
        )
    }

    fun openAccessibilitySettings(customMsg: String? = null): AutomationExecutionResult {
        return launchIntentSafe(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            customMsg ?: "Opened Android Accessibility Settings."
        )
    }

    fun openAppPermissionSettings(): AutomationExecutionResult {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntentSafe(intent, "Opened JARVIS VIP 2.0 App Info & Permissions.")
    }

    private fun launchIntentSafe(intent: Intent, successMessage: String): AutomationExecutionResult {
        return try {
            context.startActivity(intent)
            AutomationExecutionResult(true, successMessage)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch intent: ${intent.action}", e)
            AutomationExecutionResult(
                false,
                "Could not execute action on this device: ${e.localizedMessage ?: "No handler found"}"
            )
        }
    }
}
