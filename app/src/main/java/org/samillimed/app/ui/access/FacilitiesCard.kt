package org.samillimed.app.ui.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

/** Only the app's owner sees this. Lists every facility with the short code its staff use to connect. */
@Composable
fun FacilitiesCard(modifier: Modifier = Modifier) {
    if (!CurrentUser.isOwner) return
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val onMainProject = remember { FacilityConnection.saved(context) == null }

    SamilliCard(modifier.fillMaxWidth()) {
        Text("Facilities", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (!onMainProject) {
            Text(
                "Facilities are managed from your own main project. Use \"Change facility\" on the sign-in screen, choose \"Use main facility\", then sign in as the owner.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
            return@SamilliCard
        }
        val items = remember { mutableStateListOf<FacilityDirectory.Entry>() }
        var adding by remember { mutableStateOf(false) }
        var name by remember { mutableStateOf("") }
        var setup by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf<String?>(null) }

        DisposableEffect(Unit) {
            val reg = FacilityDirectory.listen(
                onChange = { items.clear(); items.addAll(it) },
                onError = { message = it },
            )
            onDispose { reg.remove() }
        }

        Text(
            "Each facility has its own project and a 6-letter code. Give the code to the facility's administrator; staff type it on the sign-in screen under \"Change facility\".",
            color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
        )
        items.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(e.name.ifBlank { e.settings.projectId }, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("Code ${e.code}  ·  ${e.settings.projectId}", color = c.textSecondary, fontSize = 12.sp)
                }
                TextButton(onClick = { FacilityDirectory.remove(e.code) { err -> if (err != null) message = err } }) { Text("Remove") }
            }
        }
        if (items.isEmpty()) Text("No facilities yet.", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))

        if (!adding) {
            TextButton(onClick = { adding = true; message = null }) { Text("Add a facility") }
        } else {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormTextField(name, { name = it }, label = "Facility name")
                FormTextField(setup, { setup = it }, label = "Setup code (projectid|appid|key)", singleLine = false, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        enabled = !busy && name.isNotBlank(),
                        onClick = {
                            val s = FacilityConnection.parse(setup)
                            if (s == null) { message = "That is not a valid setup code."; return@Button }
                            busy = true; message = null
                            FacilityDirectory.register(name.trim(), s) { code, err ->
                                busy = false
                                if (code != null) { message = "Added. Facility code: $code"; name = ""; setup = ""; adding = false }
                                else message = err
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.gold, contentColor = c.onReorder),
                    ) { Text(if (busy) "Saving…" else "Add", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { adding = false; message = null }) { Text("Cancel") }
                }
            }
        }
        message?.let { Text(it, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}
