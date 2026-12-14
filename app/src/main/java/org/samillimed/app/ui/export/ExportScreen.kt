package org.samillimed.app.ui.export

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.catalog.Catalog
import org.samillimed.app.data.catalog.writeTextToUri
import org.samillimed.app.data.export.ExportRepository
import org.samillimed.app.data.export.expensesSheet
import org.samillimed.app.data.export.itemsSheet
import org.samillimed.app.data.export.productsSheet
import org.samillimed.app.data.export.servicesSheet
import org.samillimed.app.data.export.stockSheet
import org.samillimed.app.data.export.tillSheet
import org.samillimed.app.data.export.writeZipToUri
import org.samillimed.app.data.reports.Period
import org.samillimed.app.data.reports.PeriodKind
import org.samillimed.app.data.reports.buildBillsCsv
import org.samillimed.app.data.reports.periodFor
import org.samillimed.app.ui.common.ScreenHeader
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.inventory.InvChip
import org.samillimed.app.ui.theme.SamilliTheme
import java.time.LocalDate
import java.time.ZoneId

private class Part(val file: String, val build: (onText: (String) -> Unit, onFail: (String) -> Unit) -> Unit)

/** Saves the facility's own data to the phone as spreadsheets, one at a time or all together in one zip file. */
@Composable
fun ExportScreen(catalog: Catalog, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val repository = remember { ExportRepository() }
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    var rangeName by rememberSaveable { mutableStateOf("MONTH") }
    var pendingKey by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val period = remember(rangeName) {
        when (rangeName) {
            "LAST" -> periodFor(PeriodKind.LAST_MONTH, today, null, null)
            "90" -> Period(PeriodKind.CUSTOM, today.minusDays(89), today)
            else -> periodFor(PeriodKind.MONTH, today, null, null)
        }
    }
    val fromMillis = period.from.atStartOfDay(zone).toInstant().toEpochMilli()
    val toMillis = period.to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun partsFor(key: String): List<Part> {
        var cachedSales: org.samillimed.app.data.export.SalesExport? = null
        fun withSales(ok: (org.samillimed.app.data.export.SalesExport) -> Unit, fail: (String) -> Unit) {
            val have = cachedSales
            if (have != null) ok(have) else repository.loadSales(fromMillis, toMillis, { cachedSales = it; ok(it) }, fail)
        }
        val products = Part("products.csv") { ok, _ -> ok(productsSheet(catalog.products)) }
        val services = Part("services-and-lab-tests.csv") { ok, _ -> ok(servicesSheet(catalog.services)) }
        val stock = Part("stock-on-hand.csv") { ok, fail ->
            repository.loadStock({ ok(stockSheet(it, catalog.products)) }, fail)
        }
        val bills = Part("bills.csv") { ok, fail -> withSales({ ok(buildBillsCsv(it.bills)) }, fail) }
        val items = Part("items-sold.csv") { ok, fail -> withSales({ ok(itemsSheet(it)) }, fail) }
        val expenses = Part("expenses.csv") { ok, fail ->
            repository.loadExpenses(period.fromKey, period.toKey, { ok(expensesSheet(it)) }, fail)
        }
        val till = Part("cash-counts.csv") { ok, fail -> repository.loadTillCounts({ ok(tillSheet(it)) }, fail) }
        return when (key) {
            "products" -> listOf(products)
            "services" -> listOf(services)
            "stock" -> listOf(stock)
            "bills" -> listOf(bills)
            "items" -> listOf(items)
            "expenses" -> listOf(expenses)
            "till" -> listOf(till)
            else -> listOf(products, services, stock, bills, items, expenses, till)
        }
    }

    fun run(key: String, csvUri: android.net.Uri?, zipUri: android.net.Uri?) {
        val parts = partsFor(key)
        val out = LinkedHashMap<String, String>()
        busy = true
        message = null
        fun finish() {
            val ok = if (zipUri != null) writeZipToUri(context, zipUri, out) else writeTextToUri(context, csvUri!!, out.values.first())
            busy = false
            Toast.makeText(context, if (ok) "Saved" else "Could not save the file", Toast.LENGTH_LONG).show()
        }
        fun step(i: Int) {
            if (i >= parts.size) {
                finish()
                return
            }
            parts[i].build(
                { text ->
                    out[parts[i].file] = "\uFEFF" + text
                    step(i + 1)
                },
                { problem ->
                    busy = false
                    message = problem
                },
            )
        }
        step(0)
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) run(pendingKey, uri, null)
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) run("all", null, uri)
    }

    fun start(key: String, name: String) {
        if (busy) return
        pendingKey = key
        csvLauncher.launch("samillimed-$name-$today.csv")
    }

    Column(modifier.fillMaxSize().background(c.background)) {
        ScreenHeader(title = "Export data", subtitle = "Keep your own copy of your records", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Each file opens in Excel or Google Sheets. Sales, items and expenses cover the period you choose, " +
                    "and reading a long period uses more of your daily database allowance.",
                color = c.textSecondary,
                fontSize = 12.sp,
            )
            Text("Period for sales and expenses", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InvChip("This month", rangeName == "MONTH") { rangeName = "MONTH" }
                InvChip("Last month", rangeName == "LAST") { rangeName = "LAST" }
                InvChip("Last 90 days", rangeName == "90") { rangeName = "90" }
            }
            Text(period.title(), color = c.textSecondary, fontSize = 12.sp)

            ExportCard("Everything in one file", "All the sheets below, together in one zip file.", !busy) {
                if (!busy) {
                    pendingKey = "all"
                    zipLauncher.launch("samillimed-everything-$today.zip")
                }
            }
            ExportCard("Products", "Your product list with packaging and reorder levels.", !busy) { start("products", "products") }
            ExportCard("Services and lab tests", "Names, prices and categories.", !busy) { start("services", "services") }
            ExportCard("Stock on hand", "Every batch on the shelves, with expiry and cost.", !busy) { start("stock", "stock") }
            ExportCard("Bills", "One row per bill, for the chosen period.", !busy) { start("bills", "bills") }
            ExportCard("Everything sold", "One row per item sold, for the chosen period.", !busy) { start("items", "items-sold") }
            ExportCard("Expenses", "Costs recorded, for the chosen period.", !busy) { start("expenses", "expenses") }
            ExportCard("Cash counts", "Every till count, newest 500.", !busy) { start("till", "cash-counts") }

            if (busy) Text("Preparing your file…", color = c.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            message?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
private fun ExportCard(title: String, text: String, enabled: Boolean, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    SamilliCard(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Text(title, color = if (enabled) c.textPrimary else c.textMuted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(text, color = c.textSecondary, fontSize = 12.sp)
    }
}
