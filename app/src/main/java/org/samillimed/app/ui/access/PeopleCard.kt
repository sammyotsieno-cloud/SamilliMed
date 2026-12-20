package org.samillimed.app.ui.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

private class Person(val uid: String, val name: String, val email: String, val role: String, val active: Boolean)

/** An administrator adds the people who work in the facility, by name. Each person is shown by name everywhere. */
@Composable
fun PeopleCard(modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val db = remember { FacilityScope.firestore() }
    val people = remember { mutableStateListOf<Person>() }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val facilityId = FacilityScope.facilityId

    DisposableEffect(facilityId) {
        val reg = db.collection("users").whereEqualTo("facilityId", facilityId)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                people.clear()
                snap.documents.forEach { d ->
                    people.add(
                        Person(
                            d.id, d.getString("name").orEmpty(), d.getString("email").orEmpty(),
                            d.getString("role").orEmpty(), d.getBoolean("active") ?: true,
                        ),
                    )
                }
                people.sortBy { it.name.lowercase() }
            }
        onDispose { reg.remove() }
    }

    SamilliCard(modifier.fillMaxWidth()) {
        Text("Accounts", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(
            "Everyone who signs in here, shown by name. Switch an account off when someone leaves.",
            color = c.textSecondary, fontSize = 12.sp,
        )
        people.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(p.name.ifBlank { p.email }, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(p.email, color = c.textSecondary, fontSize = 12.sp)
                }
                // Only people added through this screen can be switched here; the owner and managers stay as they are.
                if (p.role == "staff") {
                    Switch(checked = p.active, onCheckedChange = { on ->
                        db.collection("users").document(p.uid).update("active", on)
                            .addOnFailureListener { message = "Could not change ${p.name.ifBlank { p.email }}." }
                    })
                }
            }
        }
        if (!adding) {
            TextButton(onClick = { adding = true; message = null }) { Text("Add an account") }
        } else {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Full name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    email, { email = it.trim() }, label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    password, { password = it }, label = { Text("Starting password (6+ characters)") }, singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        enabled = !busy && name.isNotBlank() && email.contains("@") && password.length >= 6,
                        onClick = {
                            busy = true; message = null
                            createPerson(name.trim(), email, password, facilityId, db) { error ->
                                busy = false
                                if (error == null) {
                                    message = "${name.trim()} added."
                                    name = ""; email = ""; password = ""; adding = false
                                } else message = error
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.gold, contentColor = c.onReorder),
                    ) { Text(if (busy) "Adding…" else "Add", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { adding = false; message = null }) { Text("Cancel") }
                }
            }
        }
        message?.let { Text(it, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/**
 * Makes the sign-in on a second, throw-away connection so the administrator stays signed in,
 * then writes the person's record. Calls back with null on success or a plain message.
 */
private fun createPerson(
    name: String, email: String, password: String, facilityId: String,
    db: com.google.firebase.firestore.FirebaseFirestore,
    done: (String?) -> Unit,
) {
    val base = FacilityConnection.app()
    val helper = try {
        FirebaseApp.getInstance("people")
    } catch (e: IllegalStateException) {
        FirebaseApp.initializeApp(base.applicationContext, base.options, "people")
    }
    val auth = FirebaseAuth.getInstance(helper)
    auth.createUserWithEmailAndPassword(email, password)
        .addOnSuccessListener { result ->
            val uid = result.user?.uid
            auth.signOut()
            if (uid == null) { done("Could not create the sign-in."); return@addOnSuccessListener }
            db.collection("users").document(uid).set(
                mapOf(
                    "email" to email, "name" to name, "facilityId" to facilityId,
                    "role" to "staff", "active" to true,
                ),
            ).addOnSuccessListener { done(null) }
                .addOnFailureListener { done("The sign-in was made but the record was refused. Update the facility rules, then try again.") }
        }
        .addOnFailureListener { e ->
            done(
                when {
                    e.message?.contains("already in use", true) == true -> "That email already has an account."
                    e.message?.contains("badly formatted", true) == true -> "That email does not look right."
                    else -> "Could not add this person. Check the connection and try again."
                },
            )
        }
}
