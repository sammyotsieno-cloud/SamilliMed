package org.samillimed.app.ui.access

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.data.facility.FacilityProvisioner
import org.samillimed.app.data.facility.NewAdmin
import org.samillimed.app.data.facility.Provisional
import org.samillimed.app.data.facility.rememberOwnerGoogleSignIn
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

/** Only the app's owner sees this. Creates facilities and lists them with the short code their staff use. */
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
        var deleting by remember { mutableStateOf<FacilityDirectory.Entry?>(null) }
        var creating by remember { mutableStateOf(FacilityProvisioner.loadProvisional(context) != null) }
        var name by remember { mutableStateOf("") }
        var setup by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf<String?>(null) }
        val signIn = rememberOwnerGoogleSignIn()
        val scope = rememberCoroutineScope()

        DisposableEffect(Unit) {
            val reg = FacilityDirectory.listen(onChange = { items.clear(); items.addAll(it) }, onError = { message = it })
            onDispose { reg.remove() }
        }

        Text(
            "Each facility has its own project and a 6-letter code. Give the code to the facility's administrator; staff type it under \"Change facility\" on the sign-in screen.",
            color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp),
        )
        var resetting by remember { mutableStateOf<FacilityDirectory.Entry?>(null) }
        items.forEach { e ->
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(e.name.ifBlank { e.settings.projectId }, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("Code ${e.code}  ·  ${e.settings.projectId}", color = c.textSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { resetting = e }) { Text("Reset password") }
                    TextButton(onClick = { FacilityDirectory.remove(e.code) { err -> if (err != null) message = err } }) { Text("Unlist") }
                    TextButton(onClick = { deleting = e }) { Text("Delete", color = c.urgent, fontWeight = FontWeight.Bold) }
                }
            }
        }
        resetting?.let { ResetPasswordDialog(it, onClose = { resetting = null }) }
        if (items.isEmpty()) Text("No facilities yet.", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))

        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { creating = true }) { Text("Create a facility", fontWeight = FontWeight.Bold) }
            TextButton(onClick = { adding = !adding; message = null }) { Text("Add an existing one") }
        }
        if (items.isNotEmpty()) {
            TextButton(enabled = !busy, onClick = {
                busy = true; message = "Asking Google for permission…"
                signIn signInDone@{ token, err ->
                    if (token == null) { busy = false; message = err; return@signInDone }
                    scope.launch {
                        var ok = 0
                        val failed = mutableListOf<String>()
                        for (e in items.toList()) {
                            message = "Updating rules: ${e.name.ifBlank { e.settings.projectId }}…"
                            try {
                                withContext(Dispatchers.IO) { FacilityProvisioner.publishRules(context, token, e.settings.projectId) }
                                ok++
                            } catch (ex: Exception) { failed.add(e.name.ifBlank { e.settings.projectId }) }
                        }
                        busy = false
                        message = "Rules version ${FacilityProvisioner.RULES_VERSION} published to $ok facilities." +
                            if (failed.isEmpty()) "" else " Failed: ${failed.joinToString()}."
                    }
                }
            }) { Text("Update rules on all facilities") }
        }
        var found by remember { mutableStateOf<List<FacilityProvisioner.FoundProject>?>(null) }
        var foundToken by remember { mutableStateOf<String?>(null) }
        var deletingFound by remember { mutableStateOf<FacilityProvisioner.FoundProject?>(null) }
        val mainId = remember { runCatching { com.google.firebase.FirebaseApp.getInstance().options.projectId }.getOrNull() }
        TextButton(enabled = !busy, onClick = {
            busy = true; message = "Asking Google for permission…"
            signIn signInFind@{ token, err ->
                if (token == null) { busy = false; message = err; return@signInFind }
                scope.launch {
                    try {
                        found = withContext(Dispatchers.IO) { FacilityProvisioner.findSamilliProjects(token) { message = it } }
                        foundToken = token
                        message = "Found ${found?.size ?: 0} SamilliMed projects on your Google account."
                    } catch (ex: Exception) { message = ex.message ?: "Could not list your projects." }
                    busy = false
                }
            }
        }) { Text("Find all SamilliMed projects") }
        found?.forEach { f ->
            val listed = items.firstOrNull { it.settings.projectId == f.projectId }
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text(f.name, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    f.projectId + "  ·  " + when {
                        f.projectId == mainId -> "your main project"
                        listed != null -> "on your list, code ${listed.code}"
                        else -> "not on your list"
                    },
                    color = c.textSecondary, fontSize = 12.sp,
                )
                if (f.projectId != mainId) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (listed == null) TextButton(enabled = !busy, onClick = {
                        val t = foundToken ?: return@TextButton
                        busy = true; message = "Adding ${f.name}…"
                        scope.launch {
                            try {
                                val key = withContext(Dispatchers.IO) { FacilityProvisioner.appApiKey(t, f.projectId, f.appId) }
                                FacilityDirectory.register(f.name, FacilityConnection.Settings(f.projectId, f.appId, key)) { code, err ->
                                    busy = false
                                    message = if (code != null) "Added ${f.name}. Facility code: $code" else err
                                }
                            } catch (ex: Exception) { busy = false; message = ex.message ?: "Could not add it." }
                        }
                    }) { Text("Add to list") }
                    TextButton(onClick = { deletingFound = f }) { Text("Delete", color = c.urgent, fontWeight = FontWeight.Bold) }
                }
            }
        }
        deletingFound?.let { f ->
            DeleteFoundDialog(f, foundToken, onClose = { deletingFound = null }, onDeleted = {
                found = found?.filter { it.projectId != f.projectId }
                items.firstOrNull { it.settings.projectId == f.projectId }?.let { FacilityDirectory.remove(it.code) { } }
                deletingFound = null
            })
        }
        if (adding) {
            Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormTextField(name, { name = it }, label = "Facility name")
                FormTextField(setup, { setup = it }, label = "Setup code (projectid|appid|key)", singleLine = false, minLines = 2)
                Button(
                    enabled = !busy && name.isNotBlank(),
                    onClick = {
                        val s = FacilityConnection.parse(setup)
                        if (s == null) { message = "That is not a valid setup code."; return@Button }
                        busy = true; message = null
                        FacilityDirectory.register(name.trim(), s) { code, err ->
                            busy = false
                            if (code != null) { message = "Added. Facility code: $code"; name = ""; setup = ""; adding = false } else message = err
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.gold, contentColor = c.onReorder),
                ) { Text("Add", fontWeight = FontWeight.Bold) }
            }
        }
        message?.let { Text(it, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (creating) CreateFacilityDialog(onClose = { creating = false })
        deleting?.let { DeleteFacilityDialog(it, onClose = { deleting = null }) }
    }
}

@Composable
private fun DeleteFacilityDialog(entry: FacilityDirectory.Entry, onClose: () -> Unit) {
    val c = SamilliTheme.colors
    val scope = rememberCoroutineScope()
    val signIn = rememberOwnerGoogleSignIn()
    val isMain = remember { runCatching { com.google.firebase.FirebaseApp.getInstance().options.projectId }.getOrNull() == entry.settings.projectId }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val label = entry.name.ifBlank { entry.settings.projectId }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Delete $label?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isMain) {
                    Text("This is your own main project. It cannot be deleted from the app.", color = c.urgent, fontSize = 13.sp)
                } else {
                    Text(
                        "This deletes the facility's whole project: every product, stock record, sale, account and setting. " +
                            "Everyone signed in to it loses access at once. Google keeps a deleted project for about 30 days, " +
                            "but the app cannot bring it back.",
                        color = c.textPrimary, fontSize = 13.sp,
                    )
                    FormTextField(typed, { typed = it.uppercase().trim() }, label = "Type the facility code ${entry.code} to confirm")
                }
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && !isMain && typed == entry.code,
                onClick = {
                    busy = true; error = null
                    signIn signInDel@{ token, err ->
                        if (token == null) { busy = false; error = err; return@signInDel }
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { FacilityProvisioner.deleteProject(token, entry.settings.projectId) }
                                FacilityDirectory.remove(entry.code) { busy = false; onClose() }
                            } catch (e: Exception) {
                                busy = false
                                error = e.message ?: "Could not delete the facility."
                            }
                        }
                    }
                },
            ) { Text(if (busy) "Deleting…" else "Delete forever", color = c.urgent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun DeleteFoundDialog(f: FacilityProvisioner.FoundProject, token: String?, onClose: () -> Unit, onDeleted: () -> Unit) {
    val c = SamilliTheme.colors
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Delete ${f.name}?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "This deletes the whole project ${f.projectId}: every product, stock record, sale, account and setting. " +
                        "Everyone signed in to it loses access at once. Google keeps a deleted project for about 30 days, " +
                        "but the app cannot bring it back.",
                    color = c.textPrimary, fontSize = 13.sp,
                )
                FormTextField(typed, { typed = it.uppercase().trim() }, label = "Type DELETE to confirm")
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && token != null && typed == "DELETE", onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { FacilityProvisioner.deleteProject(token!!, f.projectId) }
                        onDeleted()
                    } catch (e: Exception) {
                        busy = false
                        error = (e.message ?: "Could not delete the project.") + "\nIf the sign-in has expired, tap Find all SamilliMed projects again."
                    }
                }
            }) { Text(if (busy) "Deleting…" else "Delete forever", color = c.urgent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}

private fun copyText(context: android.content.Context, label: String, text: String) {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun ResetPasswordDialog(entry: FacilityDirectory.Entry, onClose: () -> Unit) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signIn = rememberOwnerGoogleSignIn()
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var newPassword by remember { mutableStateOf<String?>(null) }
    val label = entry.name.ifBlank { entry.settings.projectId }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Reset a password", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val done = newPassword
                if (done == null) {
                    Text("Sets a new password for one account at $label. The old password stops working at once.", color = c.textSecondary, fontSize = 13.sp)
                    FormTextField(email, { email = it.trim() }, label = "The person's sign-in email")
                } else {
                    Text("New password for ${email.lowercase()}:", color = c.textPrimary, fontSize = 13.sp)
                    Text(done, color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Give it to them privately. The app cannot show it again.", color = c.urgent, fontSize = 12.sp)
                    TextButton(onClick = { copyText(context, "Password", done) }) { Text("Copy password") }
                }
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            if (newPassword == null) {
                TextButton(enabled = !busy && email.contains("@"), onClick = {
                    busy = true; error = null
                    signIn signInReset@{ token, err ->
                        if (token == null) { busy = false; error = err; return@signInReset }
                        scope.launch {
                            try {
                                newPassword = withContext(Dispatchers.IO) { FacilityProvisioner.resetPassword(token, entry.settings.projectId, email) }
                            } catch (e: Exception) {
                                error = e.message ?: "Could not reset the password."
                            }
                            busy = false
                        }
                    }
                }) { Text(if (busy) "Working…" else "Reset", fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onClose) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = { if (newPassword == null) TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}

private enum class Stage { Form, Working, NeedSignIn, Done, Failed }

@Composable
private fun CreateFacilityDialog(onClose: () -> Unit) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signIn = rememberOwnerGoogleSignIn()
    val unfinished = remember { FacilityProvisioner.loadProvisional(context) }

    var name by remember { mutableStateOf(unfinished?.name.orEmpty()) }
    var adminsText by remember { mutableStateOf(unfinished?.admins?.joinToString("\n") { "${it.first}, ${it.second}" }.orEmpty()) }
    var stage by remember { mutableStateOf(if (unfinished != null) Stage.Form else Stage.Form) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var provisional by remember { mutableStateOf<Provisional?>(unfinished) }
    var token by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<List<NewAdmin>>(emptyList()) }
    var code by remember { mutableStateOf("") }

    fun parseAdmins(): List<Pair<String, String>>? {
        val rows = adminsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) return null
        return rows.map { row ->
            val parts = row.split(",").map { it.trim() }
            if (parts.size != 2 || parts[0].isBlank() || !parts[1].contains("@")) return null
            parts[0] to parts[1].lowercase()
        }
    }

    // Second half starts by itself once the owner has switched sign-in on in Firebase.
    fun watchAndFinish(p: Provisional, t: String) {
        stage = Stage.NeedSignIn
        scope.launch {
            while (stage == Stage.NeedSignIn) {
                val ready = withContext(Dispatchers.IO) { FacilityProvisioner.authReady(t, p.projectId) }
                if (ready) break
                delay(5_000)
            }
            if (stage != Stage.NeedSignIn) return@launch
            stage = Stage.Working
            try {
                val admins = withContext(Dispatchers.IO) { FacilityProvisioner.finish(context, t, p) { status = it } }
                status = "Adding to your list…"
                FacilityDirectory.register(p.name, FacilityConnection.Settings(p.projectId, p.appId, p.apiKey)) { c2, err ->
                    if (c2 != null) { code = c2; created = admins; stage = Stage.Done } else { error = err; stage = Stage.Failed }
                }
            } catch (e: Exception) {
                error = e.message ?: "Something went wrong."; stage = Stage.Failed
            }
        }
    }

    fun start() {
        error = null
        val admins = parseAdmins()
        if (name.isBlank() || admins == null) {
            error = "Enter the facility name, and one administrator per line as: Full name, email"; return
        }
        status = "Asking Google for permission…"; stage = Stage.Working
        signIn signInDone@{ t, err ->
            if (t == null) { error = err; stage = Stage.Form; return@signInDone }
            token = t
            val existing = provisional
            if (existing != null) { watchAndFinish(existing, t); return@signInDone }
            scope.launch {
                try {
                    val p = withContext(Dispatchers.IO) { FacilityProvisioner.createProject(context, t, name.trim(), admins) { status = it } }
                    provisional = p
                    watchAndFinish(p, t)
                } catch (e: Exception) {
                    error = e.message ?: "Something went wrong."; stage = Stage.Failed
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (stage == Stage.Form || stage == Stage.Done || stage == Stage.Failed) onClose() },
        title = { Text("Create a facility", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (stage) {
                    Stage.Form -> {
                        if (unfinished != null) Text("An unfinished facility, ${unfinished.name}, is waiting. Tap Start to carry on with it.", color = c.textSecondary, fontSize = 13.sp)
                        FormTextField(name, { name = it }, label = "Facility name")
                        FormTextField(adminsText, { adminsText = it }, label = "Administrators (Full name, email — one per line)", singleLine = false, minLines = 3)
                        Text("Google will ask you to sign in and allow this. Creating takes a few minutes.", color = c.textSecondary, fontSize = 12.sp)
                    }
                    Stage.Working -> Text(status.ifBlank { "Working…" }, color = c.textPrimary, fontSize = 14.sp)
                    Stage.NeedSignIn -> {
                        Text("One step left, in Firebase. Tap the button, then:", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("1. Tap Get started.\n2. Under Sign-in method, tap Email/Password, switch on the first option, and Save.\n3. Come back here. It carries on by itself.", color = c.textSecondary, fontSize = 13.sp)
                        TextButton(onClick = {
                            provisional?.let { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FacilityProvisioner.authPage(it.projectId)))) }
                        }) { Text("Open Firebase Authentication", fontWeight = FontWeight.Bold) }
                        Text("Waiting for sign-in to be switched on…", color = c.textSecondary, fontSize = 12.sp)
                    }
                    Stage.Done -> {
                        Text("Facility ready. Facility code: $code", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Give each administrator their sign-in below. They should keep the password private.", color = c.textSecondary, fontSize = 12.sp)
                        Text("Write these down or copy them now. The app cannot show a password again.", color = c.urgent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        created.forEach {
                            Text("${it.name}\n${it.email}\nPassword: ${it.password}", color = c.textPrimary, fontSize = 13.sp)
                            TextButton(onClick = { copyText(context, "Password for ${it.email}", it.password) }) { Text("Copy password") }
                        }
                    }
                    Stage.Failed -> Text("It stopped: ${error.orEmpty()}\n\nNothing is lost. Tap Start to carry on from where it stopped.", color = c.urgent, fontSize = 13.sp)
                }
                if (stage == Stage.Form) error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            when (stage) {
                Stage.Form, Stage.Failed -> TextButton(onClick = { start() }) { Text("Start", fontWeight = FontWeight.Bold) }
                Stage.Done -> TextButton(onClick = onClose) { Text("Done", fontWeight = FontWeight.Bold) }
                else -> {}
            }
        },
        dismissButton = {
            if (stage == Stage.Form || stage == Stage.Failed) TextButton(onClick = onClose) { Text("Close") }
        },
    )
}
