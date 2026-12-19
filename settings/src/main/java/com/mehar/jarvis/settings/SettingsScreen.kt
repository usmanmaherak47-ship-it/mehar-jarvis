package com.mehar.jarvis.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mehar.jarvis.core.DeveloperAttribution
import com.mehar.jarvis.core.security.BiometricLockHelper
import com.mehar.jarvis.core.security.PinUnlockResult
import com.mehar.jarvis.core.security.SecureKeyStoreProvider
import com.mehar.jarvis.core.security.OwnerSessionManager
import com.mehar.jarvis.core.security.changeOwnerPinOffMain
import com.mehar.jarvis.core.security.configureOwnerPinOffMain
import com.mehar.jarvis.core.security.tryUnlockWithPinOffMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SettingsPalette(
    val background: Color,
    val surface: Color,
    val border: Color,
    val accent: Color,
    val onSurface: Color,
    val muted: Color
)

private fun paletteFor(theme: AppTheme): SettingsPalette = when (theme) {
    AppTheme.COSMIC_NEON -> SettingsPalette(
        background = Color(0xFF050816),
        surface = Color(0xFF0F1738),
        border = Color(0xFF7C3AED),
        accent = Color(0xFF00E5FF),
        onSurface = Color(0xFFF8FAFC),
        muted = Color(0xFF94A3B8)
    )
    AppTheme.MIDNIGHT_CYAN -> SettingsPalette(
        background = Color(0xFF03131A),
        surface = Color(0xFF082A33),
        border = Color(0xFF14B8A6),
        accent = Color(0xFF67E8F9),
        onSurface = Color(0xFFECFEFF),
        muted = Color(0xFF94A3B8)
    )
    AppTheme.SUNSET_EMBER -> SettingsPalette(
        background = Color(0xFF1B0A12),
        surface = Color(0xFF2B1220),
        border = Color(0xFFF97316),
        accent = Color(0xFFFBBF24),
        onSurface = Color(0xFFFFF7ED),
        muted = Color(0xFFD6A99B)
    )
}

/**
 * Functional Settings screen: Owner Profile, Security & Screen Lock, Appearance/Theme,
 * English/Urdu language, Persona, Privacy, Application Information, Developer Attribution
 * and Version. Every interactive control updates persisted state immediately.
 */
@Composable
fun SettingsScreen(
    ownerSessionManager: OwnerSessionManager,
    appVersion: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { SettingsStore(SecureKeyStoreProvider.get(context.applicationContext)) }
    var settings by remember { mutableStateOf(store.load()) }
    val palette = paletteFor(settings.theme)
    val isUrdu = settings.language == AppLanguage.URDU
    val s: (String, String) -> String = { en, ur -> if (isUrdu) ur else en }

    val isAuthenticated by ownerSessionManager.isAuthenticated.collectAsState()
    val isConfigured by ownerSessionManager.isOwnerLockConfigured.collectAsState()
    val lockoutSnapshot by ownerSessionManager.lockoutRemainingMillis.collectAsState()
    val biometricAvailable = remember(context) { BiometricLockHelper.isBiometricAvailable(context) }

    var lockoutSeconds by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        ownerSessionManager.refreshLockoutStatus()
    }
    LaunchedEffect(lockoutSnapshot) {
        if (lockoutSnapshot > 0L) {
            var remaining = lockoutSnapshot
            while (remaining > 0L) {
                lockoutSeconds = (remaining + 999L) / 1000L
                delay(500L)
                remaining -= 500L
            }
        }
        lockoutSeconds = 0L
    }

    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    var ownerNameInput by remember(settings.ownerName) { mutableStateOf(settings.ownerName) }
    var noteInput by remember(settings.customPersonaNote) { mutableStateOf(settings.customPersonaNote) }

    var setupPin by remember { mutableStateOf("") }
    var setupConfirm by remember { mutableStateOf("") }
    var unlockPin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }

    fun report(message: String, error: Boolean = false) {
        feedback = message
        isError = error
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = s("Settings", "ترتیبات"),
                color = palette.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp
            )

            // 1. Owner Profile + 2. Security & Screen Lock
            SettingsSection(title = s("Owner Profile", "مالک کا پروفائل"), palette = palette) {
                Text(
                    text = "${
                        s("Owner", "مالک")
                    }: ${settings.ownerName}  •  ${
                        s("Session", "سیشن")
                    }: ${if (isAuthenticated) s("Unlocked", "کھلا") else s("Locked", "مقفل")}",
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = ownerNameInput,
                    onValueChange = { ownerNameInput = it.take(60) },
                    label = { Text(s("Owner display name", "مالک کا نام")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val clean = ownerNameInput.trim().ifEmpty { "Owner" }
                        if (store.saveOwnerName(clean)) {
                            settings = settings.copy(ownerName = clean)
                            ownerNameInput = clean
                            report("Owner profile updated.")
                        } else {
                            report("Could not save Owner profile (secure storage unavailable).", error = true)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.border)
                ) {
                    Text(s("Save Profile", "پروفائل محفوظ کریں"))
                }
            }

            SettingsSection(title = s("Security & Screen Lock", "سیکیورٹی اور اسکرین لاک"), palette = palette) {
                Text(
                    text = when {
                        !isConfigured -> s(
                            "No Owner PIN configured. Create a 4–12 digit PIN to protect Owner Memory.",
                            "کوئی مالک پن سیٹ نہیں ہے۔ مالک میموری کے تحفظ کے لیے 4 تا 12 ہندسوں کا پن بنائیں۔"
                        )
                        isAuthenticated -> s("Owner session is unlocked.", "مالک سیشن کھلا ہے۔")
                        else -> s("Owner session is locked. Authenticate to continue.", "مالک سیشن مقفل ہے۔ جاری رکھنے کے لیے تصدیق کریں۔")
                    },
                    color = palette.muted,
                    fontSize = 12.sp
                )

                if (lockoutSeconds > 0L) {
                    Text(
                        text = s(
                            "Too many failed attempts. Try again in ${lockoutSeconds}s.",
                            "بہت زیادہ غلط کوششیں۔ ${lockoutSeconds} سیکنڈ بعد دوبارہ کوشش کریں۔"
                        ),
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }

                if (!isConfigured) {
                    OutlinedTextField(
                        value = setupPin,
                        onValueChange = { setupPin = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("New PIN (4–12 digits)", "نیا پن (4 تا 12 ہندسے)")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = setupConfirm,
                        onValueChange = { setupConfirm = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("Confirm PIN", "پن کی تصدیق")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            report("Saving PIN…")
                            scope.launch {
                                val result = ownerSessionManager.configureOwnerPinOffMain(setupPin, setupConfirm)
                                busy = false
                                if (result.isSuccess) {
                                    setupPin = ""
                                    setupConfirm = ""
                                    report("Owner PIN configured. Unlock the session to use Owner Memory.")
                                } else {
                                    report(result.exceptionOrNull()?.message ?: "Could not configure Owner PIN.", error = true)
                                }
                            }
                        },
                        enabled = !busy && setupPin.isNotEmpty() && setupConfirm.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s("Create Owner PIN", "مالک پن بنائیں"))
                    }
                } else if (!isAuthenticated) {
                    OutlinedTextField(
                        value = unlockPin,
                        onValueChange = { unlockPin = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("Owner PIN", "مالک پن")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            report("Verifying PIN…")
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
                                        error = true
                                    )
                                    is PinUnlockResult.LockedOut -> report(
                                        "Locked out. Try again in ${(result.remainingMillis + 999L) / 1000L}s.",
                                        error = true
                                    )
                                    PinUnlockResult.NotConfigured -> report(
                                        "Owner PIN is not configured yet.",
                                        error = true
                                    )
                                }
                            }
                        },
                        enabled = !busy && unlockPin.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s("Unlock Owner Session", "مالک سیشن کھولیں"))
                    }
                    if (biometricAvailable && settings.biometricUnlockEnabled) {
                        OutlinedButton(
                            onClick = {
                                if (busy) return@OutlinedButton
                                BiometricLockHelper.authenticate(
                                    context = context,
                                    title = "Mehar Jarvis AI — Owner Unlock",
                                    subtitle = "Confirm your identity to unlock the Owner session",
                                    onSuccess = {
                                        ownerSessionManager.markBiometricAuthenticated()
                                        report("Owner session unlocked with device biometrics.")
                                    },
                                    onError = { message -> report(message, error = true) }
                                )
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(s("Unlock with Biometrics", "بایومیٹرکس سے کھولیں"), color = palette.accent)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("Current PIN", "موجودہ پن")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("New PIN (4–12 digits)", "نیا پن (4 تا 12 ہندسے)")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmNewPin,
                        onValueChange = { confirmNewPin = it.filter(Char::isDigit).take(12) },
                        label = { Text(s("Confirm New PIN", "نئے پن کی تصدیق")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (busy) return@Button
                                busy = true
                                report("Updating PIN…")
                                scope.launch {
                                    val result = ownerSessionManager.changeOwnerPinOffMain(
                                        currentPin, newPin, confirmNewPin
                                    )
                                    busy = false
                                    if (result.isSuccess) {
                                        currentPin = ""
                                        newPin = ""
                                        confirmNewPin = ""
                                        report("Owner PIN changed successfully.")
                                    } else {
                                        report(result.exceptionOrNull()?.message ?: "Could not change Owner PIN.", error = true)
                                    }
                                }
                            },
                            enabled = !busy && currentPin.isNotEmpty() && newPin.isNotEmpty() && confirmNewPin.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(s("Change PIN", "پن تبدیل کریں"))
                        }
                        OutlinedButton(
                            onClick = {
                                ownerSessionManager.lock()
                                report("Owner session locked.")
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(s("Lock Session", "سیشن مقفل کریں"), color = palette.accent)
                        }
                    }
                }

                if (biometricAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = s("Allow biometric unlock", "بایومیٹرک ان لاک کی اجازت دیں"),
                            color = palette.onSurface,
                            fontSize = 13.sp
                        )
                        Switch(
                            checked = settings.biometricUnlockEnabled,
                            onCheckedChange = { checked ->
                                if (store.saveBiometricEnabled(checked)) {
                                    settings = settings.copy(biometricUnlockEnabled = checked)
                                } else {
                                    report("Could not save biometric preference.", error = true)
                                }
                            }
                        )
                    }
                } else {
                    Text(
                        text = s(
                            "Biometric authentication is not available on this device. Use your Owner PIN.",
                            "اس ڈیوائس پر بایومیٹرک تصدیق دستیاب نہیں۔ مالک پن استعمال کریں۔"
                        ),
                        color = palette.muted,
                        fontSize = 11.sp
                    )
                }

                feedback?.let { message ->
                    Text(
                        text = message,
                        color = if (isError) Color(0xFFEF4444) else palette.accent,
                        fontSize = 12.sp
                    )
                }
            }

            // 3. Appearance & Theme + 4. Language
            SettingsSection(title = s("Appearance & Language", "ظاہری شکل اور زبان"), palette = palette) {
                Text(
                    text = s("Theme", "تھیم"),
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppTheme.entries.forEach { theme ->
                        val selected = settings.theme == theme
                        OutlinedButton(
                            onClick = {
                                if (store.saveTheme(theme)) {
                                    settings = settings.copy(theme = theme)
                                    report("Theme changed to ${theme.displayName}.")
                                } else {
                                    report("Could not save theme.", error = true)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = theme.displayName.substringBefore(' '),
                                color = if (selected) palette.accent else palette.muted,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Text(
                    text = s("Language", "زبان"),
                    color = palette.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { language ->
                        val selected = settings.language == language
                        OutlinedButton(
                            onClick = {
                                if (store.saveLanguage(language)) {
                                    settings = settings.copy(language = language)
                                    report("Language set to ${language.displayName}.")
                                } else {
                                    report("Could not save language.", error = true)
                                }
                            }
                        ) {
                            Text(
                                text = language.displayName,
                                color = if (selected) palette.accent else palette.muted,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // 5. Persona
            SettingsSection(title = s("Assistant Persona", "اسسٹنٹ کا انداز"), palette = palette) {
                AssistantPersona.entries.forEach { persona ->
                    val selected = settings.assistantPersona == persona
                    OutlinedButton(
                        onClick = {
                            if (store.savePersona(persona, noteInput)) {
                                settings = settings.copy(assistantPersona = persona, customPersonaNote = noteInput.trim())
                                report("Persona saved: ${persona.displayName}.")
                            } else {
                                report("Could not save persona.", error = true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = persona.displayName,
                            color = if (selected) palette.accent else palette.muted,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(280) },
                    label = { Text(s("Custom persona notes (optional)", "ذاتی انداز کے نوٹس (اختیاری)")) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (store.savePersona(settings.assistantPersona, noteInput)) {
                            settings = settings.copy(customPersonaNote = noteInput.trim())
                            report("Persona notes saved. Applied to new AI prompts.")
                        } else {
                            report("Could not save persona notes.", error = true)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.border)
                ) {
                    Text(s("Save Persona", "انداز محفوظ کریں"))
                }
            }

            // 6. Privacy
            SettingsSection(title = s("Privacy", "رازداری"), palette = palette) {
                Text(
                    text = s(
                        "Local-first privacy: no analytics, tracking or cloud sync is configured. Owner Memory is stored in a SQLCipher-encrypted local database, and memory backups are encrypted .mjbk files. Android cloud backup is disabled.",
                        "مقامی رازداری: کوئی اینالیٹکس، ٹریکنگ یا کلاؤڈ سنک سیٹ نہیں ہے۔ مالک میموری SQLCipher انکرپٹڈ مقامی ڈیٹا بیس میں محفوظ ہے اور بیک اپ انکرپٹڈ .mjbk فائلز ہیں۔ اینڈرائیڈ کلاؤڈ بیک اپ بند ہے۔"
                    ),
                    color = palette.muted,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = s("Record activity history", "سرگرمی کی تاریخ محفوظ کریں"),
                        color = palette.onSurface,
                        fontSize = 13.sp
                    )
                    Switch(
                        checked = settings.activityHistoryEnabled,
                        onCheckedChange = { checked ->
                            if (store.saveActivityHistoryEnabled(checked)) {
                                settings = settings.copy(activityHistoryEnabled = checked)
                                report(
                                    if (checked) "Activity history preference enabled." else "Activity history preference disabled."
                                )
                            } else {
                                report("Could not save privacy preference.", error = true)
                            }
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        ownerSessionManager.lock()
                        report("Owner session locked. Sensitive Owner screens are now sealed.")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s("Lock Owner Session Now", "مالک سیشن ابھی مقفل کریں"), color = palette.accent)
                }
            }

            // 7-8. Application Information, Developer Attribution, Version
            SettingsSection(title = s("Application Information", "ایپلیکیشن کی معلومات"), palette = palette) {
                Text("${DeveloperAttribution.APP_NAME} (${DeveloperAttribution.APP_PACKAGE})", color = palette.onSurface, fontSize = 13.sp)
                Text("${s("Version", "ورژن")}: $appVersion", color = palette.muted, fontSize = 12.sp)
                Text(
                    s(
                        "Build state: core modules are wired (Gemini REST, encrypted Owner Memory, TTS/STT, agents policy, browser). Compilation and device verification are pending in the current environment; Live streaming and screen capture are not connected.",
                        "بلڈ حالت: بنیادی ماڈیولز منسلک ہیں (Gemini REST، انکرپٹڈ مالک میموری، TTS/STT، ایجنٹ پالیسی، براؤزر)۔ موجودہ ماحول میں کمپائلیشن اور ڈیوائس تصدیق باقی ہے؛ لائیو اسٹریمنگ اور اسکرین کیپچر منسلک نہیں۔"
                    ),
                    color = palette.muted,
                    fontSize = 11.sp
                )
            }

            SettingsSection(title = s("Developer Attribution & Licenses", "ڈویلپر انتساب اور لائسنس"), palette = palette) {
                Text(DeveloperAttribution.COPYRIGHT_NOTICE, color = palette.onSurface, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text("${s("Original Author", "اصل مصنف")}: ${DeveloperAttribution.ORIGINAL_AUTHOR}", color = palette.onSurface, fontSize = 12.sp)
                Text("${s("Source Repository", "سورس ریپو")}: ${DeveloperAttribution.ORIGINAL_REPO_URL}", color = palette.accent, fontSize = 12.sp)
                Text("${s("License", "لائسنس")}: ${DeveloperAttribution.LICENSE_NAME}", color = palette.muted, fontSize = 12.sp)
                Text(
                    s(
                        "TAMCL v1.0 requires retaining Tech GPTx attribution. Attribution is preserved in code and UI.",
                        "TAMCL v1.0 کے تحت Tech GPTx کا انتساب برقرار رکھنا لازمی ہے۔ یہ کوڈ اور انٹرفیس میں محفوظ ہے۔"
                    ),
                    color = palette.muted,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    palette: SettingsPalette,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
            .border(1.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
        content()
    }
}
