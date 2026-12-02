package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun AutomationScreen(
    isSamsungDevice: Boolean,
    isSamsungRoutinesAvailable: Boolean,
    isVoiceAccessInstalled: Boolean,
    accessibilityConnected: Boolean,
    onOpenApp: (String) -> Unit,
    onDraftWhatsApp: (recipient: String, message: String) -> Unit,
    onRequestPhoneCall: (phoneNumber: String) -> Unit,
    onLaunchCamera: () -> Unit,
    onSearchYoutube: (String) -> Unit,
    onOpenVoiceAccess: () -> Unit,
    onOpenSamsungRoutines: () -> Unit,
    onAccessibilityGlobalAction: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var customAppQuery by rememberSaveable { mutableStateOf("") }
    var waRecipient by rememberSaveable { mutableStateOf("") }
    var waMessage by rememberSaveable { mutableStateOf("") }
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var youtubeQuery by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .testTag("automation_screen_list")
    ) {
        item {
            Text(
                text = "Android & Samsung Automation",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Direct device actions with security confirmation gates for sensitive tasks.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. Installed Apps Launcher
        item {
            HudSectionCard(
                title = "Open Installed Apps",
                subtitle = "Launch Android & Samsung apps instantly",
                icon = Icons.Default.Apps
            ) {
                val quickApps = listOf("WhatsApp", "YouTube", "Chrome", "Maps", "Settings", "Samsung Notes")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickApps.forEach { app ->
                        AssistChip(
                            onClick = { onOpenApp(app) },
                            label = { Text(app) },
                            modifier = Modifier.testTag("quick_app_${app.lowercase().replace(" ", "_")}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customAppQuery,
                        onValueChange = { customAppQuery = it },
                        label = { Text("App name (e.g. Calculator, Gallery)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_app_input")
                    )
                    Button(
                        onClick = {
                            if (customAppQuery.isNotBlank()) {
                                onOpenApp(customAppQuery)
                            }
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("launch_custom_app_button")
                    ) {
                        Text("Open")
                    }
                }
            }
        }

        // 2. WhatsApp Message Drafter (Confirmation Required)
        item {
            HudSectionCard(
                title = "WhatsApp Message Draft",
                subtitle = "Requires confirmation before opening WhatsApp",
                icon = Icons.Default.Chat
            ) {
                OutlinedTextField(
                    value = waRecipient,
                    onValueChange = { waRecipient = it },
                    label = { Text("Phone number with country code or contact name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_recipient_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = waMessage,
                    onValueChange = { waMessage = it },
                    label = { Text("Message (Hindi or English)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_message_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (waMessage.isNotBlank()) {
                            onDraftWhatsApp(waRecipient, waMessage)
                        }
                    },
                    enabled = waMessage.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("whatsapp_draft_button")
                ) {
                    Text("Review & Draft on WhatsApp")
                }
            }
        }

        // 3. Phone Calling with Confirmation
        item {
            HudSectionCard(
                title = "Secure Phone Calling",
                subtitle = "Always confirms number before placing call",
                icon = Icons.Default.Call
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone number") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("phone_call_input")
                    )
                    Button(
                        onClick = {
                            if (phoneInput.isNotBlank()) {
                                onRequestPhoneCall(phoneInput)
                            }
                        },
                        enabled = phoneInput.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("phone_call_button")
                    ) {
                        Text("Call")
                    }
                }
            }
        }

        // 4. Camera Capture & YouTube Search
        item {
            HudSectionCard(
                title = "Camera Vision & YouTube Control",
                subtitle = "Capture photo for Gemini Vision or search YouTube",
                icon = Icons.Default.CameraAlt
            ) {
                Button(
                    onClick = onLaunchCamera,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_camera_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Camera & Analyze Photo")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = youtubeQuery,
                        onValueChange = { youtubeQuery = it },
                        label = { Text("YouTube search query") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("youtube_search_input")
                    )
                    OutlinedButton(
                        onClick = {
                            if (youtubeQuery.isNotBlank()) {
                                onSearchYoutube(youtubeQuery)
                            }
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("youtube_search_button")
                    ) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Search")
                    }
                }
            }
        }

        // 5. Accessibility Service & Android Voice Access
        item {
            HudSectionCard(
                title = "Accessibility & Voice Access",
                subtitle = if (accessibilityConnected) {
                    "JARVIS Accessibility Service: CONNECTED"
                } else {
                    "Accessibility Service disabled (user permission required)"
                },
                icon = Icons.Default.AccessibilityNew
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("HOME", "BACK", "RECENTS", "NOTIFICATIONS", "SCREENSHOT").forEach { cmd ->
                        AssistChip(
                            onClick = { onAccessibilityGlobalAction(cmd) },
                            label = { Text(cmd) },
                            modifier = Modifier.testTag("a11y_action_${cmd.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_a11y_settings_button")
                    ) {
                        Text(if (accessibilityConnected) "A11y Settings" else "Enable Service")
                    }
                    OutlinedButton(
                        onClick = onOpenVoiceAccess,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_voice_access_button")
                    ) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isVoiceAccessInstalled) "Voice Access" else "Setup Voice Access")
                    }
                }
            }
        }

        // 6. Samsung Modes & Routines Integration
        item {
            HudSectionCard(
                title = "Samsung Modes & Routines",
                subtitle = when {
                    isSamsungRoutinesAvailable -> "Samsung One UI Routines detected & ready"
                    isSamsungDevice -> "Samsung device detected • Open system routines"
                    else -> "Optimized for Samsung Galaxy A51 One UI"
                },
                icon = Icons.Default.SettingsSuggest
            ) {
                Button(
                    onClick = onOpenSamsungRoutines,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_samsung_routines_button")
                ) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Samsung Modes & Routines")
                }
            }
        }
    }
}

@Composable
private fun HudSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
