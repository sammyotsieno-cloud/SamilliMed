package org.samillimed.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.EmailAuthProvider
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.ui.theme.SamilliTheme

/** A small padlock for the "Change password" line. */
val LockIcon: ImageVector = ImageVector.Builder(
    name = "Lock", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 10f); lineTo(19f, 10f); lineTo(19f, 21f); lineTo(5f, 21f); close()
    }
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
        moveTo(8f, 10f); lineTo(8f, 7f)
        arcTo(4f, 4f, 0f, false, true, 16f, 7f)
        lineTo(16f, 10f)
    }
}.build()

/** Anyone signed in can choose their own new password. They must give the current one first. */
@Composable
fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val c = SamilliTheme.colors
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val hide = if (show) VisualTransformation.None else PasswordVisualTransformation()

    fun change() {
        val user = FacilityScope.auth().currentUser
        val email = user?.email
        when {
            user == null || email == null -> { error = "You are not signed in."; return }
            next.length < 8 -> { error = "Use at least 8 characters."; return }
            next != again -> { error = "The two new passwords are not the same."; return }
            next == current -> { error = "Choose a password different from the current one."; return }
        }
        busy = true; error = null
        user!!.reauthenticate(EmailAuthProvider.getCredential(email!!, current))
            .addOnSuccessListener {
                user.updatePassword(next)
                    .addOnSuccessListener { busy = false; done = true }
                    .addOnFailureListener { busy = false; error = "Could not change it. Check the connection and try again." }
            }
            .addOnFailureListener { busy = false; error = "The current password is wrong." }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (done) {
                    Text("Your password is changed. Use the new one next time you sign in.", color = c.textPrimary, fontSize = 14.sp)
                } else {
                    OutlinedTextField(current, { current = it }, label = { Text("Current password") }, singleLine = true, visualTransformation = hide, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(next, { next = it }, label = { Text("New password (8 or more characters)") }, singleLine = true, visualTransformation = hide, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(again, { again = it }, label = { Text("New password again") }, singleLine = true, visualTransformation = hide, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { show = !show }) { Text(if (show) "Hide passwords" else "Show passwords") }
                    error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }
        },
        confirmButton = {
            if (done) TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold) }
            else TextButton(enabled = !busy && current.isNotEmpty(), onClick = { change() }) {
                Text(if (busy) "Changing…" else "Change", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { if (!done) TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
