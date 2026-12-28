package org.samillimed.app.data.facility

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

class ProvisionException(message: String) : Exception(message)

/** A person created for a new facility, with the starting password to hand over. */
class NewAdmin(val name: String, val email: String, val password: String)

/** What the first half leaves behind, saved so the second half can carry on after the owner's one manual tap. */
class Provisional(val name: String, val projectId: String, val appId: String, val apiKey: String, val admins: List<Pair<String, String>>)

/**
 * Creates a facility on its own Firebase project through Google's web APIs, using the owner's Google sign-in.
 * It does what tools/new-facility-gcloud.sh does. Runs on a background thread: never call from the main thread.
 */
object FacilityProvisioner {
    private const val PACKAGE = "org.samillimed.app"
    private const val REGION = "africa-south1"
    private const val FACILITY_ID = "main"
    private const val PREFS = "provisional_facility"
    const val RULES_VERSION = 4

    // ---------- small HTTP helper ----------

    /** Calls about a facility's project are billed to that project (as the Cloud Shell script did), not to the owner's. */
    @Volatile private var quotaProject: String? = null


    private fun http(token: String, method: String, url: String, body: String? = null, retryDenied: Boolean = true): JSONObject {
        var tries = 0
        while (true) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 30_000
                c.readTimeout = 60_000
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("Content-Type", "application/json")
                val q = quotaProject
                if (q != null && !url.contains("cloudresourcemanager.googleapis.com") && !url.contains("serviceusage.googleapis.com")) {
                    c.setRequestProperty("X-Goog-User-Project", q)
                }
                if (method == "PATCH") {
                    c.requestMethod = "POST"
                    c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
                } else c.requestMethod = method
                if (body != null) {
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = if (text.isBlank()) JSONObject() else try { JSONObject(text) } catch (e: Exception) { JSONObject().put("raw", text.take(300)) }
                if (code in 200..299) return json
                val err = json.optJSONObject("error")
                val status = err?.optString("status").orEmpty()
                val msg = err?.optString("message").orEmpty().ifBlank { text.take(200) }
                // A new project takes a few minutes to apply the owner's permissions: wait, then try again.
                if (retryDenied && code == 403 && status == "PERMISSION_DENIED" && tries < 30) {
                    tries++
                    Thread.sleep(10_000)
                    continue
                }
                throw ProvisionException("$code $status: $msg")
            } finally {
                c.disconnect()
            }
        }
    }

    private fun pollOperation(token: String, url: String, what: String): JSONObject {
        repeat(60) {
            val r = http(token, "GET", url)
            if (r.optBoolean("done", false)) {
                r.optJSONObject("error")?.let { throw ProvisionException("$what failed: ${it.optString("message")}") }
                return r
            }
            Thread.sleep(5_000)
        }
        throw ProvisionException("$what took too long.")
    }

    private fun str(v: String) = JSONObject().put("stringValue", v)

    private fun rand(n: Int, alphabet: String): String {
        val r = SecureRandom()
        return (1..n).map { alphabet[r.nextInt(alphabet.length)] }.joinToString("")
    }

    private fun slug(name: String): String {
        val s = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(14).trim('-')
        return s.ifBlank { "facility" }
    }

    // ---------- first half: project, app, database, rules ----------

    fun createProject(
        context: Context, token: String, name: String, admins: List<Pair<String, String>>, progress: (String) -> Unit,
    ): Provisional {
        val saved = loadProvisional(context)
        if (saved != null) return saved // never start a second project on top of an unfinished one

        val projectId = "sm-${slug(name)}-${rand(4, "0123456789abcdef")}"
        quotaProject = projectId
        val display = name.filter { it.isLetterOrDigit() || it in " -'\"!" }.take(30).ifBlank { "Facility" }

        progress("Creating the project…")
        val op = http(token, "POST", "https://cloudresourcemanager.googleapis.com/v3/projects",
            JSONObject().put("projectId", projectId).put("displayName", display).toString())
        pollOperation(token, "https://cloudresourcemanager.googleapis.com/v3/${op.getString("name")}", "Creating the project")

        progress("Switching on the services (a few minutes)…")
        val services = JSONArray(listOf(
            "firebase.googleapis.com", "firestore.googleapis.com", "identitytoolkit.googleapis.com",
            "firebaserules.googleapis.com", "apikeys.googleapis.com",
        ))
        val en = http(token, "POST", "https://serviceusage.googleapis.com/v1/projects/$projectId/services:batchEnable",
            JSONObject().put("serviceIds", services).toString())
        en.optString("name").takeIf { it.isNotBlank() }?.let {
            pollOperation(token, "https://serviceusage.googleapis.com/v1/$it", "Switching on the services")
        }

        progress("Making it a Firebase project…")
        val fb = http(token, "POST", "https://firebase.googleapis.com/v1beta1/projects/$projectId:addFirebase", "{}")
        pollOperation(token, "https://firebase.googleapis.com/v1/${fb.getString("name")}", "Adding Firebase")

        progress("Registering the app…")
        val app = http(token, "POST", "https://firebase.googleapis.com/v1beta1/projects/$projectId/androidApps",
            JSONObject().put("packageName", PACKAGE).put("displayName", "SamilliMed").toString())
        val appOp = pollOperation(token, "https://firebase.googleapis.com/v1/${app.getString("name")}", "Registering the app")
        val appId = appOp.optJSONObject("response")?.optString("appId").orEmpty()
        if (appId.isBlank()) throw ProvisionException("Could not read the app ID.")
        var apiKey = ""
        repeat(8) {
            if (apiKey.isBlank()) {
                val cfg = http(token, "GET", "https://firebase.googleapis.com/v1beta1/projects/$projectId/androidApps/$appId/config")
                val raw = cfg.optString("configFileContents")
                if (raw.isNotBlank()) {
                    apiKey = JSONObject(String(Base64.decode(raw, Base64.DEFAULT)))
                        .optJSONArray("client")?.optJSONObject(0)?.optJSONArray("api_key")?.optJSONObject(0)?.optString("current_key").orEmpty()
                }
                if (apiKey.isBlank()) Thread.sleep(5_000)
            }
        }
        if (apiKey.isBlank()) throw ProvisionException("Could not read the app's key.")

        progress("Creating the database…")
        try {
            val db = http(token, "POST", "https://firestore.googleapis.com/v1/projects/$projectId/databases?databaseId=(default)",
                JSONObject().put("locationId", REGION).put("type", "FIRESTORE_NATIVE").toString())
            db.optString("name").takeIf { it.isNotBlank() }?.let {
                pollOperation(token, "https://firestore.googleapis.com/v1/$it", "Creating the database")
            }
        } catch (e: ProvisionException) {
            if (e.message?.contains("ALREADY_EXISTS") != true) throw e
        }

        progress("Publishing the rules…")
        publishRules(context, token, projectId)

        val p = Provisional(name, projectId, appId, apiKey, admins)
        saveProvisional(context, p)
        return p
    }

    /** Also used by "Update rules on all facilities". */
    fun publishRules(context: Context, token: String, projectId: String) {
        quotaProject = projectId
        val rules = context.assets.open("facility_rules.txt").bufferedReader().use { it.readText() }
        val rs = http(token, "POST", "https://firebaserules.googleapis.com/v1/projects/$projectId/rulesets",
            JSONObject().put("source", JSONObject().put("files", JSONArray().put(
                JSONObject().put("name", "firestore.rules").put("content", rules)))).toString())
        val rsName = rs.getString("name")
        val rel = "projects/$projectId/releases/cloud.firestore"
        try {
            http(token, "POST", "https://firebaserules.googleapis.com/v1/projects/$projectId/releases",
                JSONObject().put("name", rel).put("rulesetName", rsName).toString())
        } catch (e: ProvisionException) {
            http(token, "PATCH", "https://firebaserules.googleapis.com/v1/$rel",
                JSONObject().put("release", JSONObject().put("name", rel).put("rulesetName", rsName)).toString())
        }
    }

    fun publishIndexes(context: Context, token: String, projectId: String) {
        quotaProject = projectId
        val idx = JSONObject(context.assets.open("facility_indexes.json").bufferedReader().use { it.readText() }).optJSONArray("indexes") ?: return
        for (i in 0 until idx.length()) {
            val o = idx.getJSONObject(i)
            val body = JSONObject().put("queryScope", o.getString("queryScope")).put("fields", o.getJSONArray("fields")).toString()
            try {
                http(token, "POST", "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/collectionGroups/${o.getString("collectionGroup")}/indexes", body)
            } catch (e: ProvisionException) { /* already there is fine */ }
        }
    }

    // ---------- resetting a password ----------

    /** Sets a new random password for the account with this email and returns it. Owner sign-in required. */
    fun resetPassword(token: String, projectId: String, email: String): String {
        quotaProject = projectId
        val lookup = http(token, "POST", "https://identitytoolkit.googleapis.com/v1/projects/$projectId/accounts:lookup",
            JSONObject().put("email", JSONArray(listOf(email.trim().lowercase()))).toString())
        val uid = lookup.optJSONArray("users")?.optJSONObject(0)?.optString("localId").orEmpty()
        if (uid.isBlank()) throw ProvisionException("No account with that email in this facility.")
        val password = rand(10, "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789")
        http(token, "POST", "https://identitytoolkit.googleapis.com/v1/projects/$projectId/accounts:update",
            JSONObject().put("localId", uid).put("password", password).toString())
        return password
    }

    // ---------- deleting a facility ----------

    /**
     * Deletes the facility's whole Google Cloud project. Google keeps it for about 30 days before it is
     * gone for good. Needs the same owner sign-in that created it.
     */
    fun deleteProject(token: String, projectId: String) {
        quotaProject = null
        val op = http(token, "DELETE", "https://cloudresourcemanager.googleapis.com/v3/projects/$projectId")
        op.optString("name").takeIf { it.isNotBlank() }?.let {
            pollOperation(token, "https://cloudresourcemanager.googleapis.com/v3/$it", "Deleting the project")
        }
    }

    // ---------- every SamilliMed project on the owner's Google account ----------

    class FoundProject(val projectId: String, val name: String, val appId: String)

    /** Lists every Firebase project the owner can open that has the SamilliMed Android app in it. */
    fun findSamilliProjects(token: String, progress: (String) -> Unit): List<FoundProject> {
        quotaProject = null
        val all = mutableListOf<Pair<String, String>>()
        var page: String? = null
        do {
            val url = "https://firebase.googleapis.com/v1beta1/projects?pageSize=100" + (page?.let { "&pageToken=$it" } ?: "")
            val r = http(token, "GET", url, retryDenied = false)
            val arr = r.optJSONArray("results") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val st = o.optString("state")
                if (st.isNotBlank() && st != "ACTIVE") continue
                all.add(o.getString("projectId") to o.optString("displayName"))
            }
            page = r.optString("nextPageToken").ifBlank { null }
        } while (page != null)

        val out = mutableListOf<FoundProject>()
        all.forEachIndexed { i, (id, nm) ->
            progress("Checking project ${i + 1} of ${all.size}…")
            try {
                val a = http(token, "GET", "https://firebase.googleapis.com/v1beta1/projects/$id/androidApps?pageSize=100", retryDenied = false)
                val apps = a.optJSONArray("apps") ?: JSONArray()
                for (k in 0 until apps.length()) {
                    val app = apps.getJSONObject(k)
                    if (app.optString("packageName") == PACKAGE) {
                        out.add(FoundProject(id, nm.ifBlank { id }, app.getString("appId"))); break
                    }
                }
            } catch (e: ProvisionException) { /* a project we cannot read is skipped */ }
        }
        return out.sortedBy { it.name.lowercase() }
    }

    /** The web API key of the SamilliMed app in a project, read from its Firebase config. */
    fun appApiKey(token: String, projectId: String, appId: String): String {
        quotaProject = null
        val r = http(token, "GET", "https://firebase.googleapis.com/v1beta1/projects/$projectId/androidApps/$appId/config", retryDenied = false)
        val raw = android.util.Base64.decode(r.getString("configFileContents"), android.util.Base64.DEFAULT)
        val cfg = JSONObject(String(raw))
        return cfg.getJSONArray("client").getJSONObject(0).getJSONArray("api_key").getJSONObject(0).getString("current_key")
    }

    // ---------- the owner's one manual tap ----------

    fun authReady(token: String, projectId: String): Boolean = try {
        quotaProject = projectId
        http(token, "GET", "https://identitytoolkit.googleapis.com/admin/v2/projects/$projectId/config"); true
    } catch (e: ProvisionException) { false }

    fun authPage(projectId: String) = "https://console.firebase.google.com/project/$projectId/authentication"

    // ---------- second half: sign-in settings, administrators, records, directory ----------

    fun finish(context: Context, token: String, p: Provisional, progress: (String) -> Unit): List<NewAdmin> {
        quotaProject = p.projectId
        progress("Switching on email sign-in…")
        http(token, "PATCH", "https://identitytoolkit.googleapis.com/admin/v2/projects/${p.projectId}/config?updateMask=signIn.email,client.permissions",
            JSONObject()
                .put("signIn", JSONObject().put("email", JSONObject().put("enabled", true).put("passwordRequired", true)))
                .put("client", JSONObject().put("permissions", JSONObject().put("disabledUserSignup", false))).toString())

        progress("Creating the facility records…")
        val doc = "https://firestore.googleapis.com/v1/projects/${p.projectId}/databases/(default)/documents"
        http(token, "PATCH", "$doc/facilities/$FACILITY_ID", JSONObject().put("fields", JSONObject()
            .put("name", str(p.name)).put("status", str("active"))).toString())
        publishIndexes(context, token, p.projectId)

        val made = mutableListOf<NewAdmin>()
        for ((name, email) in p.admins) {
            progress("Creating the account for $name…")
            val password = rand(10, "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789")
            val u = http(token, "POST", "https://identitytoolkit.googleapis.com/v1/projects/${p.projectId}/accounts",
                JSONObject().put("email", email).put("password", password).put("displayName", name).toString())
            val uid = u.optString("localId")
            if (uid.isBlank()) throw ProvisionException("Could not create the account for $name.")
            http(token, "PATCH", "$doc/users/$uid", JSONObject().put("fields", JSONObject()
                .put("email", str(email)).put("name", str(name)).put("facilityId", str(FACILITY_ID))
                .put("role", str("admin")).put("active", JSONObject().put("booleanValue", true))).toString())
            made.add(NewAdmin(name, email, password))
        }
        clearProvisional(context)
        return made
    }

    // ---------- remembering an unfinished facility ----------

    private fun saveProvisional(context: Context, p: Provisional) {
        val admins = JSONArray(p.admins.map { JSONArray(listOf(it.first, it.second)) })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("name", p.name).putString("projectId", p.projectId).putString("appId", p.appId)
            .putString("apiKey", p.apiKey).putString("admins", admins.toString()).commit()
    }

    fun loadProvisional(context: Context): Provisional? {
        val s = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val project = s.getString("projectId", null) ?: return null
        val arr = JSONArray(s.getString("admins", "[]"))
        val admins = (0 until arr.length()).map { arr.getJSONArray(it).let { a -> a.getString(0) to a.getString(1) } }
        return Provisional(s.getString("name", "").orEmpty(), project, s.getString("appId", "").orEmpty(), s.getString("apiKey", "").orEmpty(), admins)
    }

    fun clearProvisional(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
}
