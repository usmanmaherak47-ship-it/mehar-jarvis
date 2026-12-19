package com.mehar.jarvis.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

data class IntegrityCheckResult(
    val actualPackage: String,
    val expectedPackage: String,
    val packageMatches: Boolean,
    val certificatePinningConfigured: Boolean,
    val certificateMatches: Boolean?,
    val summary: String
)

/**
 * Verifies the installed application identity against the new Mehar Jarvis AI package
 * (com.mehar.jarvis) plus an optional pinned release certificate SHA-256 supplied at build time.
 *
 * Unlike the legacy Part-1..7 SecurityManager, this never terminates the process and never
 * references the old com.jarvis.assistant package. Local debug builds honestly report that
 * release certificate pinning is not configured.
 */
object PackageIntegrityChecker {

    fun verify(
        context: Context,
        expectedPackage: String,
        pinnedReleaseCertSha256: String
    ): IntegrityCheckResult {
        val actualPackage = context.packageName
        val normalizedPin = normalizeFingerprint(pinnedReleaseCertSha256)
        val pinConfigured = normalizedPin.isNotEmpty()

        if (actualPackage != expectedPackage) {
            return IntegrityCheckResult(
                actualPackage = actualPackage,
                expectedPackage = expectedPackage,
                packageMatches = false,
                certificatePinningConfigured = pinConfigured,
                certificateMatches = null,
                summary = "Package mismatch: expected $expectedPackage but running $actualPackage."
            )
        }

        if (!pinConfigured) {
            return IntegrityCheckResult(
                actualPackage = actualPackage,
                expectedPackage = expectedPackage,
                packageMatches = true,
                certificatePinningConfigured = false,
                certificateMatches = null,
                summary = "Package verified ($actualPackage). Release certificate pin is not configured for this build (debug/local)."
            )
        }

        val actualFingerprint = runCatching { signingCertificateSha256(context, actualPackage) }.getOrNull()
        if (actualFingerprint == null) {
            return IntegrityCheckResult(
                actualPackage = actualPackage,
                expectedPackage = expectedPackage,
                packageMatches = true,
                certificatePinningConfigured = true,
                certificateMatches = false,
                summary = "Package verified, but the signing certificate could not be read."
            )
        }

        val matches = actualFingerprint == normalizedPin
        return IntegrityCheckResult(
            actualPackage = actualPackage,
            expectedPackage = expectedPackage,
            packageMatches = true,
            certificatePinningConfigured = true,
            certificateMatches = matches,
            summary = if (matches) {
                "Package and release signing certificate verified."
            } else {
                "Signing certificate mismatch: installed build does not match the pinned release certificate."
            }
        )
    }

    private fun normalizeFingerprint(raw: String): String =
        raw.replace(":", "").replace(" ", "").trim().uppercase()

    private fun signingCertificateSha256(context: Context, packageName: String): String? {
        val pm = context.packageManager
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return null
            val signers = if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
            signers?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }
        val bytes = certBytes ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02X".format(it) }
    }
}
