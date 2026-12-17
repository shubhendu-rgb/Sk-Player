package com.example.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import com.example.ui.common.GlassAlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.settings.Settings
import com.example.core.settings.SettingsStore
import com.example.ui.common.PlainField

enum class PinFlow { SET, CHANGE, REMOVE }

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, hint: String) {
    TextField(
        value = value, onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) onChange(it) }, singleLine = true,
        placeholder = { Text(hint) }, visualTransformation = PasswordVisualTransformation(),
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
    )
}

/**
 * Set, change or remove the app lock code. Changing or removing first asks for the current code.
 * A secret key is compulsory: setting a lock asks for both together, so a lock can never exist without one.
 */
@Composable
fun PinDialogs(flow: PinFlow, store: SettingsStore, settings: Settings, onDone: () -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val needsOld = flow != PinFlow.SET
    val needsNew = flow != PinFlow.REMOVE
    val needsSecret = flow == PinFlow.SET || (flow == PinFlow.CHANGE && !settings.hasSecret)
    GlassAlertDialog(
        onDismissRequest = onDone,
        title = { Text(when (flow) { PinFlow.SET -> "Set app lock code"; PinFlow.CHANGE -> "Change code"; PinFlow.REMOVE -> "Remove lock" }) },
        text = {
            Column {
                if (needsOld) PinField(old, { old = it }, "Current code")
                if (needsNew) { PinField(new, { new = it }, "New code (4 to 8 digits)"); PinField(again, { again = it }, "Repeat new code") }
                if (needsSecret) {
                    Text("Secret key (required). It is the only way to reset the lock if you forget the code.", fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    PlainField(secret, { secret = it }, "Secret key")
                }
                if (flow == PinFlow.REMOVE) Text("Removing the lock also removes its secret key.", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                when {
                    needsOld && !store.checkLock(old) -> error = "Current code is wrong"
                    needsNew && new.length < 4 -> error = "Use at least 4 digits"
                    needsNew && new != again -> error = "Codes do not match"
                    needsSecret && secret.isBlank() -> error = "A secret key is required to use the lock"
                    else -> {
                        when {
                            flow == PinFlow.REMOVE -> store.removeLock()
                            needsSecret -> store.setLockAndSecret(new, secret)
                            else -> store.setLockCode(new)
                        }
                        onDone()
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

/** Shown when the secret key is opened but no lock exists yet. */
@Composable
fun NeedLockDialog(onSetLock: () -> Unit, onDone: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDone, title = { Text("Set a lock first") },
        text = { Text("The secret key belongs to the app lock. Set a lock code first; you will choose the secret key at the same time, and it is required to use the lock.") },
        confirmButton = { TextButton({ onDone(); onSetLock() }) { Text("Set lock code") } },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

/** Change (or add, for locks made before the key was compulsory) the secret key. Needs the current lock code. */
@Composable
fun SecretDialog(store: SettingsStore, onDone: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var word by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    GlassAlertDialog(
        onDismissRequest = onDone, title = { Text("Set Secret Key") },
        text = {
            Column {
                Text("This word lets you reset the lock if you forget the code.", fontSize = 13.sp)
                PinField(code, { code = it }, "Current lock code")
                PlainField(word, { word = it }, "Secret key", Modifier.padding(top = 8.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton({
                when {
                    !store.checkLock(code) -> error = "Lock code is wrong"
                    word.isBlank() -> error = "A secret key is required"
                    else -> { store.setSecretWord(word); onDone() }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}
