package org.samillimed.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.theme.SamilliTheme

/** Everyone edits their own profile here. What they save is the final word on it. */
@Composable
fun ProfileDialog(onDismiss: () -> Unit) {
    val c = SamilliTheme.colors
    val user = FacilityScope.auth().currentUser
    val uid = user?.uid
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var jobTitle by remember { mutableStateOf("") }
    var licence by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uid) {
        if (uid == null) { loaded = true; return@LaunchedEffect }
        FacilityScope.firestore().collection("users").document(uid).get()
            .addOnSuccessListener { d ->
                name = d.getString("name").orEmpty()
                phone = d.getString("phone").orEmpty()
                jobTitle = d.getString("jobTitle").orEmpty()
                licence = d.getString("licenceNo").orEmpty()
                loaded = true
            }
            .addOnFailureListener { error = "Could not load your profile. Check the connection."; loaded = true }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("My profile", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${user?.email.orEmpty()}  ·  ${CurrentUser.roleLabel()}",
                    color = c.textSecondary, fontSize = 12.sp,
                )
                if (!loaded) {
                    Text("Loading…", color = c.textSecondary, fontSize = 13.sp)
                } else {
                    FormTextField(name, { name = it }, label = "Full name")
                    FormTextField(phone, { phone = it }, label = "Phone", keyboardType = KeyboardType.Phone)
                    FormTextField(jobTitle, { jobTitle = it }, label = "Job title (for example Pharmacist)")
                    FormTextField(licence, { licence = it }, label = "Licence or registration number (optional)")
                    Text("You can change these whenever you like. What you save here is your profile; nobody else can overwrite it.", color = c.textSecondary, fontSize = 12.sp)
                }
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            TextButton(enabled = loaded && !busy && uid != null && name.isNotBlank(), onClick = {
                busy = true; error = null
                FacilityScope.firestore().collection("users").document(uid!!).update(
                    mapOf(
                        "name" to name.trim(),
                        "phone" to phone.trim(),
                        "jobTitle" to jobTitle.trim(),
                        "licenceNo" to licence.trim(),
                    ),
                ).addOnSuccessListener { busy = false; onDismiss() }
                    .addOnFailureListener { busy = false; error = it.message ?: "Could not save. Check the connection." }
            }) { Text(if (busy) "Saving…" else "Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
