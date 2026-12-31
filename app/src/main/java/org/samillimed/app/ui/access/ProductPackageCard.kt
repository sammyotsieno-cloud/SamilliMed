package org.samillimed.app.ui.access

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.samillimed.app.data.catalog.CatalogRepository
import org.samillimed.app.data.catalog.ListType
import org.samillimed.app.data.catalog.defaultLists
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.facility.FacilityDirectory
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.facility.rememberOwnerGoogleSignIn
import org.samillimed.app.data.packages.PackageOffer
import org.samillimed.app.data.packages.ProductPackages
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

/**
 * Product packages. The owner (in the main facility) sends a copy of the product list to other
 * facilities. A facility's administrator sees what arrived and accepts or rejects it. No prices.
 */
@Composable
fun ProductPackageCard(modifier: Modifier = Modifier) {
    if (!CurrentUser.isAdmin) return
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val onMain = remember { FacilityConnection.saved(context) == null }
    val canSend = CurrentUser.isOwner && onMain
    val repo = remember { CatalogRepository() }
    val products by remember(repo) { repo.productsFlow() }.collectAsState(initial = emptyList())
    val lists by remember(repo) { repo.listsFlow() }.collectAsState(initial = defaultLists)
    val offers = remember { mutableStateListOf<PackageOffer>() }
    var sending by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val reg = ProductPackages.listen { offers.clear(); offers.addAll(it) }
        onDispose { reg.remove() }
    }
    if (!canSend && offers.isEmpty()) return

    SamilliCard(modifier.fillMaxWidth()) {
        Text("Product packages", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        offers.forEach { o ->
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(o.name, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${o.count} products from ${o.sentBy.ifBlank { "the owner" }}. No prices are included.",
                    color = c.textSecondary, fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(enabled = busyId == null, onClick = {
                        busyId = o.id
                        val (added, skipped) = ProductPackages.accept(o, repo, products) { type -> lists[type] ?: defaultLists[type].orEmpty() }
                        message = "Added $added products" + if (skipped > 0) ", skipped $skipped that you already have." else "."
                        busyId = null
                    }) { Text("Accept", fontWeight = FontWeight.Bold) }
                    TextButton(enabled = busyId == null, onClick = { ProductPackages.reject(o); message = "Package rejected. Nothing was added." }) {
                        Text("Reject", color = c.urgent)
                    }
                }
            }
        }
        if (canSend) {
            Text(
                "Send a copy of your ${products.count { it.active }} active products to other facilities. Their administrator decides whether to add them.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
            )
            TextButton(onClick = { sending = true; message = null }) { Text("Send products to facilities", fontWeight = FontWeight.Bold) }
        }
        message?.let { Text(it, color = c.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
    }

    if (sending) SendPackageDialog(products = products, onClose = { sending = false }, onResult = { message = it })
}

@Composable
private fun SendPackageDialog(
    products: List<org.samillimed.app.data.catalog.Product>,
    onClose: () -> Unit,
    onResult: (String) -> Unit,
) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signIn = rememberOwnerGoogleSignIn()
    val entries = remember { mutableStateListOf<FacilityDirectory.Entry>() }
    val picked = remember { mutableStateListOf<String>() }
    var name by remember { mutableStateOf("SamilliMed products") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val mainProject = remember { runCatching { com.google.firebase.FirebaseApp.getInstance().options.projectId }.getOrNull() }

    DisposableEffect(Unit) {
        val reg = FacilityDirectory.listen(onChange = { l -> entries.clear(); entries.addAll(l.filter { it.settings.projectId != mainProject }) }, onError = { error = it })
        onDispose { reg.remove() }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Send products", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${products.count { it.active }} active products go in the package: names, ingredients, strengths, forms and units. No prices, stock or costs.", color = c.textSecondary, fontSize = 12.sp)
                FormTextField(name, { name = it.take(40) }, label = "Package name")
                Text("Send to", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (entries.isEmpty()) Text("No other facilities yet.", color = c.textSecondary, fontSize = 12.sp)
                entries.forEach { e ->
                    val on = e.settings.projectId in picked
                    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { if (on) picked.remove(e.settings.projectId) else picked.add(e.settings.projectId) }.padding(vertical = 4.dp)) {
                        Text(if (on) "☑" else "☐", color = c.textPrimary, fontSize = 18.sp)
                        Text("  " + e.name.ifBlank { e.settings.projectId }, color = c.textPrimary, fontSize = 14.sp)
                    }
                }
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && picked.isNotEmpty() && name.isNotBlank() && products.any { it.active }, onClick = {
                busy = true; error = null
                signIn signInSend@{ token, err ->
                    if (token == null) { busy = false; error = err; return@signInSend }
                    scope.launch {
                        val sentBy = CurrentUser.displayName(FacilityScope.auth().currentUser?.email)
                        val ok = mutableListOf<String>()
                        val failed = mutableListOf<String>()
                        for (e in entries.toList().filter { it.settings.projectId in picked }) {
                            try {
                                withContext(Dispatchers.IO) { ProductPackages.send(token, e.settings.projectId, name.trim(), sentBy, products) }
                                ok.add(e.name.ifBlank { e.settings.projectId })
                            } catch (ex: Exception) {
                                failed.add((e.name.ifBlank { e.settings.projectId }) + " (" + (ex.message ?: "failed") + ")")
                            }
                        }
                        busy = false
                        if (failed.isEmpty()) {
                            onResult("Sent to ${ok.joinToString()}. Their administrators will see it under Product packages.")
                            Toast.makeText(context, "Package sent", Toast.LENGTH_SHORT).show()
                            onClose()
                        } else {
                            error = "Not sent to: ${failed.joinToString("; ")}. Make sure the rules are updated on every facility (v6) and try again."
                            if (ok.isNotEmpty()) onResult("Sent to ${ok.joinToString()}.")
                        }
                    }
                }
            }) { Text(if (busy) "Sending…" else "Send", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onClose) { Text("Cancel") } },
    )
}
