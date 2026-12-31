package org.samillimed.app.data.auth

import android.content.Context
import com.google.firebase.FirebaseApp
import org.json.JSONObject
import org.samillimed.app.data.facility.FacilityConnection

/** Which facility each email signs in to, remembered on this phone, so the facility code is asked only once. */
object LoginMemory {
    private const val PREFS = "login_memory"

    class Pairing(val main: Boolean, val settings: FacilityConnection.Settings?, val name: String)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(email: String) = "p_" + email.trim().lowercase()

    fun mainProjectId(): String? = runCatching { FirebaseApp.getInstance().options.projectId }.getOrNull()

    /** True when this project id is the app's own main project. */
    fun isMainId(projectId: String) = projectId == mainProjectId()

    fun remember(c: Context, email: String, current: FacilityConnection.Settings?, name: String) {
        val o = JSONObject().put("name", name)
        if (current == null) o.put("main", true)
        else o.put("main", false).put("pid", current.projectId).put("app", current.appId).put("key", current.apiKey)
        prefs(c).edit().putString(key(email), o.toString()).apply()
    }

    fun recall(c: Context, email: String): Pairing? {
        val text = prefs(c).getString(key(email), null) ?: return null
        return runCatching {
            val o = JSONObject(text)
            if (o.optBoolean("main", false)) Pairing(true, null, o.optString("name"))
            else Pairing(false, FacilityConnection.Settings(o.getString("pid"), o.getString("app"), o.getString("key")), o.optString("name"))
        }.getOrNull()
    }

    fun forget(c: Context, email: String) { prefs(c).edit().remove(key(email)).apply() }

    /** Is this phone already connected to where the pairing points? */
    fun matchesCurrent(c: Context, p: Pairing): Boolean {
        val cur = FacilityConnection.saved(c)
        return if (p.main) cur == null else (cur?.projectId == p.settings?.projectId) || (cur == null && p.settings?.let { isMainId(it.projectId) } == true)
    }

    // After the app restarts to connect to a facility, sign-in carries on from the password step.
    fun setPending(c: Context, email: String, name: String) {
        prefs(c).edit().putString("pending_email", email.trim()).putString("pending_name", name).commit()
    }

    fun takePending(c: Context): Pair<String, String>? {
        val p = prefs(c)
        val email = p.getString("pending_email", null) ?: return null
        val name = p.getString("pending_name", "").orEmpty()
        p.edit().remove("pending_email").remove("pending_name").commit()
        return email to name
    }
}
