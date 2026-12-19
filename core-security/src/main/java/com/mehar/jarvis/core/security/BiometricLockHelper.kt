package com.mehar.jarvis.core.security

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Thin wrapper around AndroidX BiometricPrompt. Always reports availability honestly and
 * surfaces cancellation / lockout / hardware-unavailable errors instead of pretending success.
 */
object BiometricLockHelper {

    fun isBiometricAvailable(context: Context): Boolean {
        return runCatching {
            val manager = BiometricManager.from(context)
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = findFragmentActivity(context)
        if (activity == null) {
            onError("No active screen is available for the biometric prompt.")
            return
        }
        if (!isBiometricAvailable(activity)) {
            onError("Biometric authentication is not available on this device. Use your Owner PIN.")
            return
        }

        val executor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity.mainExecutor
        } else {
            ContextCompat.getMainExecutor(activity)
        }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_CANCELED -> onError("Biometric authentication cancelled.")
                    else -> onError(
                        errString.toString().ifBlank {
                            "Biometric authentication failed (code $errorCode)."
                        }
                    )
                }
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setNegativeButtonText("Cancel")
            .build()

        runCatching { prompt.authenticate(promptInfo) }.onFailure { error ->
            onError("Unable to start biometric prompt: ${error.message ?: "unknown error"}")
        }
    }

    private fun findFragmentActivity(context: Context?): FragmentActivity? {
        var current = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return current as? FragmentActivity
    }
}
