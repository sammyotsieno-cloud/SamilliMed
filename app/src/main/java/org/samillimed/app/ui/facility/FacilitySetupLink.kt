package org.samillimed.app.ui.facility

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.theme.SamilliTheme

/** Shows which facility this phone uses, and connects it with the facility's short code. */
@Composable
fun FacilitySetupLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = SamilliTheme.colors
    var open by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    val saved = remember(open) { FacilityConnection.saved(context) }

    Column(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (saved == null) "Main facility" else "Facility: ${saved.projectId}",
            color = c.textMuted,
            fontSize = 11.sp,
        )
        Row {
            TextButton(onClick = { forgot = true }) { Text("Forgot password?", fontWeight = FontWeight.Bold) }
            TextButton(onClick = { open = true }) { Text("Change facility", fontWeight = FontWeight.Bold) }
        }
    }

    if (open) SetupDialog(onDismiss = { open = false })
    if (forgot) ForgotPasswordDialog(onDismiss = { forgot = false })
}

@Composable
private fun SetupDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val c = SamilliTheme.colors
    var facilityCode by remember { mutableStateOf("") }
    var setupCode by remember { mutableStateOf("") }
    var advanced by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val current = remember { FacilityConnection.saved(context) }
    val doneMessage = done

    fun connect(settings: FacilityConnection.Settings, name: String) {
        FacilityConnection.save(context, settings)
        done = "Connected to $name. The app must close and open again to use it."
    }

    AlertDialog(
        onDismissRequest = { if (doneMessage == null && !busy) onDismiss() },
        title = { Text("Your facility", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (doneMessage != null) {
                    Text(doneMessage, color = c.textPrimary, fontSize = 14.sp)
                } else {
                    if (!advanced) {
                        Text(
                            "Enter the 6-letter facility code your administrator gave you.",
                            color = c.textSecondary, fontSize = 13.sp,
                        )
                        FormTextField(
                            value = facilityCode,
                            onValueChange = { facilityCode = FacilityDirectory.clean(it).take(6); error = null },
                            label = "Facility code",
                            capitalization = KeyboardCapitalization.Characters,
                        )
                    } else {
                        Text("Paste the long setup code instead.", color = c.textSecondary, fontSize = 13.sp)
                        FormTextField(
                            value = setupCode,
                            onValueChange = { setupCode = it; error = null },
                            label = "Setup code",
                            singleLine = false,
                            minLines = 2,
                        )
                    }
                    TextButton(onClick = { advanced = !advanced; error = null }) {
                        Text(if (advanced) "Use the facility code instead" else "I have a long setup code")
                    }
                    if (current != null) {
                        Text("Connected now to ${current.projectId}.", color = c.textSecondary, fontSize = 12.sp)
                    }
                    error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }
        },
        confirmButton = {
            if (doneMessage == null) {
                TextButton(enabled = !busy, onClick = {
                    error = null
                    if (!advanced) {
                        busy = true
                        FacilityDirectory.lookup(facilityCode) { entry, message ->
                            busy = false
                            if (entry == null) error = message else connect(entry.settings, entry.name.ifBlank { entry.settings.projectId })
                        }
                    } else {
                        val settings = FacilityConnection.parse(setupCode)
                        if (settings == null) error = "That is not a valid setup code. It should look like projectid|1:123:android:abc|AIza…"
                        else connect(settings, settings.projectId)
                    }
                }) { Text(if (busy) "Checking…" else "Connect", fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = { android.os.Process.killProcess(android.os.Process.myPid()) }) {
                    Text("Close app", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (doneMessage == null) {
                Row {
                    if (current != null) {
                        TextButton(enabled = !busy, onClick = {
                            FacilityConnection.clear(context)
                            done = "Done. The app must close and open again to use the main facility."
                        }) { Text("Use main facility") }
                    }
                    TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
                }
            }
        },
    )
}

@Composable
private fun ForgotPasswordDialog(onDismiss: () -> Unit) {
    val c = SamilliTheme.colors
    var email by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Forgot password", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!sent) {
                    Text("Enter your sign-in email. If it has an account, a link to choose a new password is sent to it. Check the spam folder too.", color = c.textSecondary, fontSize = 13.sp)
                    FormTextField(email, { email = it.trim() }, label = "Email")
                } else {
                    Text("If that email has an account, a reset link is on its way. If nothing arrives, ask an administrator to reset it for you.", color = c.textPrimary, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            if (!sent) {
                TextButton(enabled = !busy && email.contains("@"), onClick = {
                    busy = true
                    org.samillimed.app.data.facility.FacilityScope.auth().sendPasswordResetEmail(email)
                        .addOnCompleteListener { busy = false; sent = true }
                }) { Text(if (busy) "Sending…" else "Send link", fontWeight = FontWeight.Bold) }
            } else TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { if (!sent) TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
