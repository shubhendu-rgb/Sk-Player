package com.example.ui.lock

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.core.settings.SettingsStore
import com.example.ui.common.PlainField
import com.example.ui.common.vibrate
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import com.example.core.settings.Settings

const val MAX_ATTEMPTS = 5

fun biometricAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

fun promptBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
    })
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Sk Player").setNegativeButtonText("Use PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
    )
}

/** Full-screen PIN pad. Nothing behind it is composed while it is showing. */
@Composable
fun LockScreen(store: SettingsStore, settings: Settings, activity: FragmentActivity, onUnlocked: () -> Unit) {
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var resetOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val tooMany = settings.wrongAttempts >= MAX_ATTEMPTS

    LaunchedEffect(Unit) { if (settings.fingerprint && biometricAvailable(activity)) promptBiometric(activity, onUnlocked) }

    fun press(d: String) {
        if (entry.length >= 8) return
        entry += d; error = false; vibrate(context, settings.vibration)
    }
    fun submit() {
        if (entry.length < 4) return
        if (store.checkLock(entry)) onUnlocked() else { entry = ""; error = true }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Sk Player is locked", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(maxOf(4, entry.length)) { i -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < entry.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)) }
        }
        if (error) Text("Wrong code. Attempts: ${settings.wrongAttempts} of $MAX_ATTEMPTS", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del")).forEach { row ->
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                when (k) {
                                    "del" -> { entry = entry.dropLast(1) }
                                    "bio" -> { if (settings.fingerprint && biometricAvailable(activity)) promptBiometric(activity, onUnlocked) }
                                    else -> { press(k) }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (k) {
                            "del" -> Icon(Icons.Rounded.Backspace, "Delete digit")
                            "bio" -> if (settings.fingerprint) Icon(Icons.Rounded.Fingerprint, "Fingerprint")
                            else -> Text(k, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
        TextButton({ submit() }, Modifier.padding(top = 12.dp), enabled = entry.length >= 4) { Text("Unlock") }
        if (tooMany && settings.secretHash.isNotEmpty()) TextButton({ resetOpen = true }) { Text("Reset Lock") }
    }

    if (resetOpen) {
        var word by remember { mutableStateOf("") }
        var bad by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { resetOpen = false }, title = { Text("Reset Lock") },
            text = { Column { Text("Enter your secret key to remove the lock."); PlainField(word, { word = it; bad = false }, "Secret key", Modifier.padding(top = 8.dp)); if (bad) Text("Wrong secret key", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) } },
            confirmButton = { TextButton({ if (store.checkSecret(word)) { resetOpen = false; onUnlocked() } else bad = true }) { Text("Reset") } },
            dismissButton = { TextButton({ resetOpen = false }) { Text("Cancel") } },
        )
    }
}
