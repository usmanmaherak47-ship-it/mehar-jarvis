package com.mehar.jarvis.dashboard.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.core.security.BiometricLockHelper
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.core.security.PinUnlockResult
import com.mehar.jarvis.core.security.changeOwnerPinOffMain
import com.mehar.jarvis.core.security.configureOwnerPinOffMain
import com.mehar.jarvis.core.security.tryUnlockWithPinOffMain
import com.mehar.jarvis.dashboard.R
import com.mehar.jarvis.dashboard.theme.MeharColors
import com.mehar.jarvis.dashboard.theme.neonGlassCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Owner identity gate backed by the single central [OwnerSessionManager].
 *
 * Supports first-time PIN setup, PIN unlock, PIN change (wrong current PIN attempts count
 * toward shared lockout), real BiometricPrompt unlock, and explicit lock. All PBKDF2 work
 * runs through the off-main helpers in :core-security.
 */
@Composable
fun OwnerProfileCard(
    ownerSessionManager: OwnerSessionManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isAuthenticated by ownerSessionManager.isAuthenticated.collectAsState()
    val isLockConfigured by ownerSessionManager.isOwnerLockConfigured.collectAsState()
    val reportedLockoutMillis by ownerSessionManager.lockoutRemainingMillis.collectAsState()

    var setupPin by remember { mutableStateOf("") }
    var setupConfirmPin by remember { mutableStateOf("") }
    var unlockPin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }
    var lockoutSeconds by remember { mutableLongStateOf(0L) }

    val biometricAvailable = remember(context) {
        BiometricLockHelper.isBiometricAvailable(context)
    }

    LaunchedEffect(Unit) {
        ownerSessionManager.refreshLockoutStatus()
    }

    LaunchedEffect(reportedLockoutMillis) {
        var remaining = reportedLockoutMillis.coerceAtLeast(0L)
        while (remaining > 0L) {
            lockoutSeconds = (remaining + 999L) / 1000L
            delay(500L)
            remaining -= 500L
        }
        lockoutSeconds = 0L
    }

    fun report(message: String, isError: Boolean = false) {
        feedback = message
        feedbackIsError = isError
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .neonGlassCard(16.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isAuthenticated) Icons.Default.VerifiedUser else Icons.Default.Lock,
                contentDescription = null,
                tint = if (isAuthenticated) MeharColors.EmeraldOnline else MeharColors.AmberWarn,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = when {
                        isAuthenticated -> "Owner Session Active"
                        isLockConfigured -> stringResource(R.string.owner_locked_title)
                        else -> "Owner PIN Not Configured"
                    },
                    color = MeharColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(
                    text = when {
                        isAuthenticated -> "Central Owner identity is unlocked for sensitive operations."
                        isLockConfigured -> stringResource(R.string.owner_locked_desc)
                        else -> "Create a 4–12 digit Owner PIN to protect the central Owner identity."
                    },
                    color = MeharColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        if (lockoutSeconds > 0L) {
            Text(
                text = "Too many failed attempts. Try again in ${lockoutSeconds}s.",
                color = MeharColors.AmberWarn,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }

        when {
            !isLockConfigured -> {
                OutlinedTextField(
                    value = setupPin,
                    onValueChange = { setupPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("New Owner PIN (4–12 digits)") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = setupConfirmPin,
                    onValueChange = { setupConfirmPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("Confirm Owner PIN") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        report("Creating Owner PIN…")
                        scope.launch {
                            val result = ownerSessionManager.configureOwnerPinOffMain(setupPin, setupConfirmPin)
                            busy = false
                            if (result.isSuccess) {
                                setupPin = ""
                                setupConfirmPin = ""
                                report("Owner PIN configured. Unlock the Owner session to continue.")
                            } else {
                                report(result.exceptionOrNull()?.message ?: "Could not configure Owner PIN.", true)
                            }
                        }
                    },
                    enabled = !busy && setupPin.isNotEmpty() && setupConfirmPin.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MeharColors.NeonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (busy) "Saving PIN…" else "Create Owner PIN")
                }
            }

            !isAuthenticated -> {
                OutlinedTextField(
                    value = unlockPin,
                    onValueChange = { unlockPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("Owner PIN (4–12 digits)") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        report("Verifying Owner PIN…")
                        scope.launch {
                            val result = ownerSessionManager.tryUnlockWithPinOffMain(unlockPin)
                            busy = false
                            when (result) {
                                PinUnlockResult.Unlocked -> {
                                    unlockPin = ""
                                    report("Owner session unlocked.")
                                }
                                is PinUnlockResult.Invalid -> report(
                                    "Incorrect PIN. Attempts remaining: ${result.attemptsRemaining}.",
                                    true
                                )
                                is PinUnlockResult.LockedOut -> {
                                    lockoutSeconds = (result.remainingMillis + 999L) / 1000L
                                    report(
                                        "Too many failed attempts. Try again in ${(result.remainingMillis + 999L) / 1000L}s.",
                                        true
                                    )
                                }
                                PinUnlockResult.NotConfigured -> report(
                                    "Owner PIN is not configured yet.",
                                    true
                                )
                            }
                        }
                    },
                    enabled = !busy && unlockPin.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MeharColors.NeonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (busy) "Unlocking…" else stringResource(R.string.owner_unlock_action))
                }

                if (biometricAvailable) {
                    OutlinedButton(
                        onClick = {
                            if (busy) return@OutlinedButton
                            // Success is granted ONLY from the real BiometricPrompt callback.
                            BiometricLockHelper.authenticate(
                                context = context,
                                title = "Mehar Jarvis AI — Owner Unlock",
                                subtitle = "Confirm your identity to unlock the Owner session",
                                onSuccess = {
                                    ownerSessionManager.markBiometricAuthenticated()
                                    report("Owner session unlocked with device biometrics.")
                                },
                                onError = { message -> report(message, true) }
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Unlock with Device Biometrics", color = MeharColors.NeonCyan)
                    }
                }
            }

            else -> {
                Text(
                    text = "Change Owner PIN",
                    color = MeharColors.NeonCyan,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { currentPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("Current Owner PIN") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("New Owner PIN (4–12 digits)") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmNewPin,
                    onValueChange = { confirmNewPin = it.filter(Char::isDigit).take(12) },
                    label = { Text("Confirm New Owner PIN") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (busy) return@Button
                        busy = true
                        report("Updating Owner PIN…")
                        scope.launch {
                            val result = ownerSessionManager.changeOwnerPinOffMain(
                                currentPin,
                                newPin,
                                confirmNewPin
                            )
                            busy = false
                            if (result.isSuccess) {
                                currentPin = ""
                                newPin = ""
                                confirmNewPin = ""
                                report("Owner PIN changed successfully.")
                            } else {
                                report(result.exceptionOrNull()?.message ?: "Could not change Owner PIN.", true)
                            }
                        }
                    },
                    enabled = !busy && currentPin.isNotEmpty() && newPin.isNotEmpty() && confirmNewPin.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = MeharColors.NeonPurple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (busy) "Updating…" else "Change Owner PIN")
                }

                OutlinedButton(
                    onClick = {
                        ownerSessionManager.lock()
                        currentPin = ""
                        newPin = ""
                        confirmNewPin = ""
                        report("Owner session locked.")
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(stringResource(R.string.owner_lock_action), color = MeharColors.NeonCyan)
                }
            }
        }

        feedback?.let { message ->
            Text(
                text = message,
                color = if (feedbackIsError) MeharColors.CrimsonError else MeharColors.NeonCyan,
                fontSize = 12.sp
            )
        }

        if (!biometricAvailable && isLockConfigured && !isAuthenticated) {
            Text(
                text = "Biometric authentication is not available on this device. Use your Owner PIN.",
                color = MeharColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}
