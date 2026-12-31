package org.samillimed.app.data.facility

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Puts a facility's code inside the facility's own database, so its administrators can read it.
 * The owner writes it through Google's API (the owner's Google sign-in), which the rules do not block.
 * Runs on a background thread.
 */
object FacilityCodeSync {
    fun write(token: String, projectId: String, code: String) {
        val body = JSONObject().put("fields", JSONObject().put("code", JSONObject().put("stringValue", code))).toString()
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/facilities/main/settings/facilityCode"
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 30_000; c.readTimeout = 60_000
            c.requestMethod = "POST"
            c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("X-Goog-User-Project", projectId)
            c.doOutput = true
            c.outputStream.use { it.write(body.toByteArray()) }
            val status = c.responseCode
            if (status !in 200..299) {
                val text = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException("Google said $status: ${text.take(160)}")
            }
        } finally {
            c.disconnect()
        }
    }
}
