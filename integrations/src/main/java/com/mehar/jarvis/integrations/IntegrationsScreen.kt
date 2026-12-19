package com.mehar.jarvis.integrations

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.ai.gemini.GeminiApiClient
import com.mehar.jarvis.core.security.SecureKeyStoreProvider
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IntegrationBg = Color(0xFF050816)
private val IntegrationCard = Color(0xFF0F1738)
private val IntegrationBorder = Color(0xFF334155)
private val IntegrationCyan = Color(0xFF00E5FF)
private val IntegrationPurple = Color(0xFF7C3AED)
private val IntegrationText = Color(0xFFF8FAFC)
private val IntegrationMuted = Color(0xFF94A3B8)
private val IntegrationGreen = Color(0xFF22C55E)
private val IntegrationRed = Color(0xFFEF4444)
private val IntegrationAmber = Color(0xFFF59E0B)

/**
 * Integrations hub: encrypted Gemini/YouTube API key storage, real Gemini connection test,
 * Android Permissions Manager, and persistent redacted activity history.
 */
@Composable
fun IntegrationsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val keyStore = remember(context) {
        IntegrationKeyStore(SecureKeyStoreProvider.get(context.applicationContext))
    }
    val logStore = remember(context) {
        ActivityLogStore(SecureKeyStoreProvider.get(context.applicationContext))
    }
    val geminiClient = remember { GeminiApiClient() }

    var geminiKeyInput by remember { mutableStateOf("") }
    var youtubeKeyInput by remember { mutableStateOf("") }
    var geminiConfigured by remember { mutableStateOf(keyStore.hasGeminiApiKey()) }
    var youtubeConfigured by remember { mutableStateOf(keyStore.hasYouTubeApiKey()) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }
    var logEntries by remember { mutableStateOf(logStore.entries()) }
    var permissionItems by remember { mutableStateOf(PermissionsManager.snapshot(context)) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionItems = PermissionsManager.snapshot(context)
        if (logStore.append("Runtime permission request completed.")) {
            logEntries = logStore.entries()
        }
    }

    fun report(message: String, isError: Boolean = false) {
        feedback = message
        feedbackIsError = isError
    }

    fun appendLog(message: String) {
        if (logStore.append(message)) {
            logEntries = logStore.entries()
        }
    }

    fun refreshPermissions() {
        permissionItems = PermissionsManager.snapshot(context)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IntegrationBg)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Integrations",
            color = IntegrationText,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp
        )
        Text(
            text = "API credentials are stored in Android Keystore-encrypted preferences and are never logged or hardcoded.",
            color = IntegrationMuted,
            fontSize = 12.sp
        )

        feedback?.let { message ->
            Text(
                text = message,
                color = if (feedbackIsError) IntegrationRed else IntegrationCyan,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }

        IntegrationSection(title = "Gemini AI Brain") {
            Text(
                text = if (geminiConfigured) {
                    "Gemini API key: Saved securely (not yet verified in this session)"
                } else {
                    "Gemini API key: Not configured"
                },
                color = if (geminiConfigured) IntegrationGreen else IntegrationAmber,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = geminiKeyInput,
                onValueChange = { geminiKeyInput = it.take(200) },
                label = { Text("Gemini API key (AIza…)") },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (busy) return@Button
                        keyStore.saveGeminiApiKey(geminiKeyInput)
                            .onSuccess {
                                geminiKeyInput = ""
                                geminiConfigured = true
                                appendLog("Gemini API key saved to encrypted storage.")
                                report("Gemini API key saved. Run Test Connection to verify it.")
                            }
                            .onFailure {
                                report(it.message ?: "Could not save Gemini API key.", true)
                            }
                    },
                    enabled = !busy && geminiKeyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = IntegrationPurple),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Key")
                }
                Button(
                    onClick = {
                        if (busy) return@Button
                        val keyForTest = geminiKeyInput.trim().ifEmpty {
                            keyStore.getGeminiApiKey().orEmpty()
                        }
                        busy = true
                        report("Testing Gemini connection…")
                        scope.launch {
                            val result = geminiClient.testConnection(keyForTest)
                            busy = false
                            result.onSuccess { elapsedMillis ->
                                appendLog("Gemini connection test succeeded in ${elapsedMillis}ms.")
                                report("Gemini connection succeeded in ${elapsedMillis} ms.")
                            }.onFailure { error ->
                                appendLog("Gemini connection test failed: ${error.message ?: "unknown error"}")
                                report(error.message ?: "Gemini connection test failed.", true)
                            }
                        }
                    },
                    enabled = !busy && (geminiKeyInput.isNotBlank() || geminiConfigured),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0891B2)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (busy) "Testing…" else "Test Connection")
                }
            }
            OutlinedButton(
                onClick = {
                    if (keyStore.clearGeminiApiKey()) {
                        geminiKeyInput = ""
                        geminiConfigured = false
                        appendLog("Gemini API key cleared.")
                        report("Gemini API key cleared.")
                    } else {
                        report("Could not clear Gemini API key from secure storage.", true)
                    }
                },
                enabled = !busy && geminiConfigured,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear Gemini Key", color = IntegrationCyan)
            }
            Text(
                text = "Test Connection calls the official HTTPS Gemini endpoint using the x-goog-api-key header. HTTP, timeout and network errors are shown without exposing the key.",
                color = IntegrationMuted,
                fontSize = 11.sp
            )
        }

        IntegrationSection(title = "YouTube API") {
            Text(
                text = if (youtubeConfigured) {
                    "YouTube API key: Saved securely (no YouTube API verification implemented)"
                } else {
                    "YouTube API key: Not configured"
                },
                color = if (youtubeConfigured) IntegrationGreen else IntegrationAmber,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = youtubeKeyInput,
                onValueChange = { youtubeKeyInput = it.take(200) },
                label = { Text("YouTube API key (AIza…)") },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        keyStore.saveYouTubeApiKey(youtubeKeyInput)
                            .onSuccess {
                                youtubeKeyInput = ""
                                youtubeConfigured = true
                                appendLog("YouTube API key saved to encrypted storage.")
                                report("YouTube API key saved.")
                            }
                            .onFailure {
                                report(it.message ?: "Could not save YouTube API key.", true)
                            }
                    },
                    enabled = !busy && youtubeKeyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = IntegrationPurple),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Key")
                }
                OutlinedButton(
                    onClick = {
                        if (keyStore.clearYouTubeApiKey()) {
                            youtubeKeyInput = ""
                            youtubeConfigured = false
                            appendLog("YouTube API key cleared.")
                            report("YouTube API key cleared.")
                        } else {
                            report("Could not clear YouTube API key from secure storage.", true)
                        }
                    },
                    enabled = !busy && youtubeConfigured,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Key", color = IntegrationCyan)
                }
            }
            Text(
                text = "The YouTube key is stored encrypted only. No YouTube API request or official YouTube workflow is connected yet.",
                color = IntegrationMuted,
                fontSize = 11.sp
            )
        }

        IntegrationSection(title = "Android Permissions Manager") {
            Text(
                text = "Status is read live from Android. Special access permissions open the relevant system settings screen.",
                color = IntegrationMuted,
                fontSize = 11.sp
            )
            permissionItems.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.title,
                            color = IntegrationText,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                        Text(
                            text = when (item.state) {
                                AppPermissionState.GRANTED -> "Granted"
                                AppPermissionState.DENIED -> "Not Granted"
                                AppPermissionState.NOT_APPLICABLE -> "N/A"
                            },
                            color = when (item.state) {
                                AppPermissionState.GRANTED -> IntegrationGreen
                                AppPermissionState.DENIED -> IntegrationAmber
                                AppPermissionState.NOT_APPLICABLE -> IntegrationMuted
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = item.description,
                        color = IntegrationMuted,
                        fontSize = 11.sp
                    )
                }
            }
            Button(
                onClick = {
                    permissionLauncher.launch(PermissionsManager.runtimePermissionsToRequest())
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = IntegrationPurple),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Request Runtime Permissions")
            }
            OutlinedButton(
                onClick = {
                    val opened = PermissionsManager.openAppSettings(context)
                    refreshPermissions()
                    if (opened) {
                        appendLog("Opened Android app settings.")
                        report("App settings opened. Return and refresh to view changes.")
                    } else {
                        report("Could not open Android app settings on this device.", true)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Open App Settings", color = IntegrationCyan)
            }
            OutlinedButton(
                onClick = {
                    val opened = PermissionsManager.openOverlaySettings(context)
                    refreshPermissions()
                    if (opened) {
                        appendLog("Opened overlay permission settings.")
                        report("Overlay permission settings opened.")
                    } else {
                        report("Could not open overlay permission settings.", true)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Overlay Permission Settings", color = IntegrationCyan)
            }
            OutlinedButton(
                onClick = {
                    val opened = PermissionsManager.openBatteryOptimizationSettings(context)
                    refreshPermissions()
                    if (opened) {
                        appendLog("Opened battery optimization settings.")
                        report("Battery optimization settings opened.")
                    } else {
                        report("Could not open battery optimization settings.", true)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Battery Optimization Settings", color = IntegrationCyan)
            }
            OutlinedButton(
                onClick = {
                    refreshPermissions()
                    report("Permission status refreshed from Android.")
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Refresh Permission Status", color = IntegrationCyan)
            }
        }

        IntegrationSection(title = "Activity History") {
            if (logEntries.isEmpty()) {
                Text(
                    text = "No activity recorded yet.",
                    color = IntegrationMuted,
                    fontSize = 12.sp
                )
            } else {
                logEntries.asReversed().take(20).forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Text(
                            text = timeFormatter.format(Date(entry.timestampMillis)),
                            color = IntegrationCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = entry.message,
                            color = IntegrationText,
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        logEntries = logStore.entries()
                        report("Activity history refreshed.")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Refresh", color = IntegrationCyan)
                }
                OutlinedButton(
                    onClick = {
                        if (logStore.clear()) {
                            logEntries = emptyList()
                            report("Activity history cleared.")
                        } else {
                            report("Could not clear activity history.", true)
                        }
                    },
                    enabled = logEntries.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Logs", color = IntegrationCyan)
                }
            }
            Text(
                text = "Privacy: logs are capped at ${ActivityLogStore.MAX_ENTRIES} entries, redacted before storage, and never contain API keys.",
                color = IntegrationMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun IntegrationSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(IntegrationCard)
            .border(1.dp, IntegrationBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = IntegrationCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        content()
    }
}
