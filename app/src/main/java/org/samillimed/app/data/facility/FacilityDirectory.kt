package org.samillimed.app.data.facility

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.security.SecureRandom

/**
 * The owner's list of facilities, kept in the app's own (default) project at facilityCodes/{CODE}.
 * A phone that has never signed in can look up ONE facility by its short code, and cannot list them.
 * The values are the same ones in a setup code and are not secrets: the database rules protect the data.
 */
object FacilityDirectory {
    private const val COLLECTION = "facilityCodes"
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    class Entry(val code: String, val name: String, val settings: FacilityConnection.Settings)

    /** Always the built-in project, even when the phone is connected to a facility. */
    private fun db() = FirebaseFirestore.getInstance()

    fun clean(code: String) = code.uppercase().filter { it in ALPHABET }

    fun newCode(): String {
        val r = SecureRandom()
        return (1..6).map { ALPHABET[r.nextInt(ALPHABET.length)] }.joinToString("")
    }

    /** onResult gets the entry, or null plus a plain message. */
    fun lookup(code: String, onResult: (Entry?, String?) -> Unit) {
        val c = clean(code)
        if (c.length != 6) { onResult(null, "A facility code has 6 letters and numbers."); return }
        db().collection(COLLECTION).document(c).get()
            .addOnSuccessListener { d ->
                val s = d.toEntry()
                if (s == null) onResult(null, "No facility has that code. Check it with the owner.") else onResult(s, null)
            }
            .addOnFailureListener { onResult(null, "Could not reach the server. Check the connection and try again.") }
    }

    /** Owner only (the rules enforce it). */
    fun register(name: String, settings: FacilityConnection.Settings, onDone: (code: String?, error: String?) -> Unit) {
        val code = newCode()
        db().collection(COLLECTION).document(code).set(
            mapOf("name" to name, "projectId" to settings.projectId, "appId" to settings.appId, "apiKey" to settings.apiKey),
        ).addOnSuccessListener { onDone(code, null) }
            .addOnFailureListener { onDone(null, "Could not save. Only the owner can add facilities, from the owner's own project.") }
    }

    fun remove(code: String, onDone: (String?) -> Unit) {
        db().collection(COLLECTION).document(code).delete()
            .addOnSuccessListener { onDone(null) }
            .addOnFailureListener { onDone("Could not remove it.") }
    }

    fun listen(onChange: (List<Entry>) -> Unit, onError: (String) -> Unit): ListenerRegistration =
        db().collection(COLLECTION).addSnapshotListener { snap, e ->
            if (e != null) { onError("Could not load the facilities."); return@addSnapshotListener }
            if (snap != null) onChange(snap.documents.mapNotNull { it.toEntry() }.sortedBy { it.name.lowercase() })
        }

    private fun com.google.firebase.firestore.DocumentSnapshot.toEntry(): Entry? {
        if (!exists()) return null
        val s = FacilityConnection.parse("${getString("projectId")}|${getString("appId")}|${getString("apiKey")}") ?: return null
        return Entry(id, getString("name").orEmpty(), s)
    }
}
