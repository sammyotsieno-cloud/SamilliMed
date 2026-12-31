package org.samillimed.app.ui.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.ui.theme.SamilliTheme
import java.security.SecureRandom

/**
 * Gives a facility a new code. The old code stops working at once for anyone who still has to type it
 * (new phones, new staff). Phones that are already connected keep working: they saved the facility
 * settings, not the code. The owner's main project is used, so this only runs in the main facility.
 */
@Composable
fun ChangeCodeDialog(entry: FacilityDirectory.Entry, onClose: () -> Unit) {
    val c = SamilliTheme.colors
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var newCode by remember { mutableStateOf<String?>(null) }
    val label = entry.name.ifBlank { entry.settings.projectId }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Change the code", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val done = newCode
                if (done == null) {
                    Text(
                        "$label now uses code ${entry.code}. A new code replaces it, and the old one stops working at once. " +
                            "Phones already signed in to the facility are not affected. Give the new code to anyone who still has to enter it.",
                        color = c.textSecondary, fontSize = 13.sp,
                    )
                } else {
                    Text("New code for $label:", color = c.textPrimary, fontSize = 13.sp)
                    Text(done, color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("The old code ${entry.code} no longer works.", color = c.textSecondary, fontSize = 12.sp)
                }
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            if (newCode == null) {
                TextButton(enabled = !busy, onClick = {
                    busy = true; error = null
                    changeCode(entry.code) { code, err ->
                        busy = false
                        if (code != null) newCode = code else error = err
                    }
                }) { Text(if (busy) "Working…" else "Change code", fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onClose) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = { if (newCode == null) TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}


private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ"

private fun changeCode(old: String, done: (String?, String?) -> Unit) {
    val db = FirebaseFirestore.getInstance()
    val rnd = SecureRandom()
    fun attempt(left: Int) {
        if (left == 0) { done(null, "Could not find a free code. Try again."); return }
        val code = (1..6).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("")
        db.collection("facilityCodes").document(code).get().addOnSuccessListener { taken ->
            if (taken.exists()) { attempt(left - 1); return@addOnSuccessListener }
            db.collection("facilityCodes").document(old).get().addOnSuccessListener { src ->
                val data = src.data
                if (!src.exists() || data == null) { done(null, "That facility is no longer in the list."); return@addOnSuccessListener }
                val copy = data.toMutableMap()
                if (copy.containsKey("code")) copy["code"] = code
                val batch = db.batch()
                batch.set(db.collection("facilityCodes").document(code), copy)
                batch.delete(db.collection("facilityCodes").document(old))
                batch.commit()
                    .addOnSuccessListener { done(code, null) }
                    .addOnFailureListener { done(null, "Could not change the code: ${it.message}") }
            }.addOnFailureListener { done(null, "Could not read the facility: ${it.message}") }
        }.addOnFailureListener { done(null, "Could not check the new code: ${it.message}") }
    }
    attempt(8)
}
