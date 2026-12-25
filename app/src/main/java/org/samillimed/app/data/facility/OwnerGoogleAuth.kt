package org.samillimed.app.data.facility

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

/**
 * Asks the owner to sign in with Google and allow the app to manage Google Cloud projects.
 * Returns a function: call it, and it reports (accessToken, null) or (null, plain message).
 */
@Composable
fun rememberOwnerGoogleSignIn(): ((String?, String?) -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<((String?, String?) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val cb = pending
        pending = null
        try {
            val data = res.data ?: throw IllegalStateException("cancelled")
            val r = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            val token = r.accessToken
            if (token == null) cb?.invoke(null, "Google did not give access.") else cb?.invoke(token, null)
        } catch (e: Exception) {
            cb?.invoke(null, "Google sign-in was cancelled or refused.")
        }
    }
    return { callback ->
        pending = callback
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/cloud-platform")))
            .build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { r ->
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    launcher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                } else {
                    pending = null
                    val token = r.accessToken
                    if (token == null) callback(null, "Google did not give access.") else callback(token, null)
                }
            }
            .addOnFailureListener { e ->
                pending = null
                callback(null, "Google sign-in failed: ${e.message}")
            }
    }
}
