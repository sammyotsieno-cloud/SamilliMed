package org.samillimed.app.ui.access

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.samillimed.app.data.facility.FacilityConnection
import org.samillimed.app.data.testdata.TestData
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.theme.SamilliTheme

/**
 * Practice data for trying out the app and its reports. Only works in a separate TEST facility,
 * never in the main one, because it cannot be taken out again: delete the test facility instead.
 */
@Composable
fun TestDataCard(modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val separate = remember { FacilityConnection.saved(context) != null }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(separate) {
        if (separate) loaded = runCatching { TestData.isLoaded() }.getOrDefault(false)
    }

    SamilliCard(modifier.fillMaxWidth()) {
        Text("Practice data", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (!separate) {
            Text(
                "Fills a TEST facility with products, stock and two weeks of sales so you can try the reports. " +
                    "It is switched off here because you are in your main facility. Create a test facility under " +
                    "Facilities, sign in to it, and come back to this card.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
            )
            return@SamilliCard
        }
        Text(
            "Adds your registered products plus common extras, services and lab tests, six stock deliveries, " +
                "30 days of bills (cash, M-Pesa, card) and expenses. It cannot be taken out again: when you are done, " +
                "delete this test facility from the main facility.",
            color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (loaded) {
            Text("Practice data is already loaded in this facility.", color = c.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        } else {
            Button(
                enabled = !busy, onClick = { confirm = true },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text(if (busy) "Loading…" else "Load practice data") }
        }
        message?.let {
            Text(it, color = c.textPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Load practice data?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This takes about ten minutes. Keep the app open and stay connected until it says it is done. " +
                        "Only do this in a test facility.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    busy = true
                    message = "Starting…"
                    scope.launch {
                        try {
                            message = TestData.load { message = it }
                            loaded = true
                        } catch (e: Exception) {
                            message = (e.message ?: "It stopped.") + " Delete the test facility and try with a fresh one if this keeps happening."
                        }
                        busy = false
                    }
                }) { Text("Load it", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}
