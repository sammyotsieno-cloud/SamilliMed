package org.samillimed.app.ui.access

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

/** What an administrator hands to new staff: the facility's code. Shown only inside a facility's own project. */
@Composable
fun FacilityCodeCard(modifier: Modifier = Modifier) {
    if (!CurrentUser.isAdmin) return
    val context = LocalContext.current
    if (remember { FacilityConnection.saved(context) } == null) return
    val c = SamilliTheme.colors
    var code by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val reg = FacilityScope.firestore().document(FacilityScope.path("settings") + "/facilityCode")
            .addSnapshotListener { snap, _ ->
                code = snap?.getString("code")?.takeIf { it.isNotBlank() }
                loaded = true
            }
        onDispose { reg.remove() }
    }
    if (!loaded) return

    SamilliCard(modifier.fillMaxWidth()) {
        Text("Facility code", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        val value = code
        if (value == null) {
            Text(
                "Your facility code has not reached this facility yet. Ask the owner to tap \"Update rules on all facilities\" once, and it will appear here.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            Text(value, color = c.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Text(
                "New staff type this under \"Change facility\" on the sign-in screen, then sign in with the account you create for them.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
            )
            TextButton(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Facility code", value))
                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
            }) { Text("Copy code") }
        }
    }
}
