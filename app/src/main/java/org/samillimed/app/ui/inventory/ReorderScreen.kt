package org.samillimed.app.ui.inventory

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import org.samillimed.app.data.catalog.Catalog
import org.samillimed.app.data.catalog.Product
import org.samillimed.app.data.catalog.ProductUnit
import org.samillimed.app.data.catalog.genericNames
import org.samillimed.app.data.catalog.isMedicine
import org.samillimed.app.data.catalog.strengthText
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.inventory.InventoryReader
import org.samillimed.app.data.inventory.StockBatch
import org.samillimed.app.data.inventory.formatMixedUnits
import org.samillimed.app.data.inventory.isExpired
import org.samillimed.app.data.inventory.suggestedReorderBase
import org.samillimed.app.data.reports.OrderItem
import org.samillimed.app.data.reports.ProductStat
import org.samillimed.app.data.reports.ReorderPdf
import org.samillimed.app.data.reports.currentLetterhead
import org.samillimed.app.data.reports.reorderText
import org.samillimed.app.ui.common.EmptyState
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.common.LoadingState
import org.samillimed.app.ui.common.ScreenHeader
import org.samillimed.app.ui.home.SamilliCard
import org.samillimed.app.ui.icons.SamilliIcons
import org.samillimed.app.ui.theme.SamilliTheme
import java.time.LocalDate

// ---- what the person chose, kept on this phone per facility -------------------------------------

private class Order(val unit: String, val qty: Long)

/**
 * added: products the person put on the list by hand. removed: products that qualified by themselves
 * but were taken off. orders: the unit and quantity chosen for each product.
 */
private class ReorderChoices(val added: Set<String>, val removed: Set<String>, val orders: Map<String, Order>)

private object ReorderStore {
    private fun prefs(context: Context) =
        context.getSharedPreferences("reorder_list_${FacilityScope.facilityId}", Context.MODE_PRIVATE)

    fun load(context: Context): ReorderChoices {
        val raw = prefs(context).getString("choices", null) ?: return ReorderChoices(emptySet(), emptySet(), emptyMap())
        return try {
            val o = JSONObject(raw)
            fun ids(key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
            val orders = mutableMapOf<String, Order>()
            o.optJSONObject("orders")?.let { oo ->
                oo.keys().forEach { k -> oo.getJSONObject(k).let { orders[k] = Order(it.optString("unit"), it.optLong("qty")) } }
            }
            ReorderChoices(ids("added"), ids("removed"), orders)
        } catch (e: Exception) {
            ReorderChoices(emptySet(), emptySet(), emptyMap())
        }
    }

    fun save(context: Context, c: ReorderChoices) {
        val orders = JSONObject()
        c.orders.forEach { (k, v) -> orders.put(k, JSONObject().put("unit", v.unit).put("qty", v.qty)) }
        val o = JSONObject().put("added", JSONArray(c.added.toList())).put("removed", JSONArray(c.removed.toList())).put("orders", orders)
        prefs(context).edit().putString("choices", o.toString()).apply()
    }
}

// ---- the screen ---------------------------------------------------------------------------------

private class ReorderRow(
    val product: Product,
    val onHandBase: Long,
    val byHand: Boolean,
    val suggestedBase: Long,
    val soldBase: Long = 0L,
    val days: Int = 0,
)

/** The unit and quantity that count for this row: what the person chose, or a sensible first guess. */
private fun effectiveOrder(row: ReorderRow, choices: ReorderChoices): Pair<ProductUnit, Long> {
    val p = row.product
    val saved = choices.orders[p.id]
    val unit = p.units.firstOrNull { it.name == saved?.unit } ?: (p.units.maxByOrNull { it.baseQty } ?: p.units.first())
    if (saved != null && p.units.any { it.name == saved.unit }) return unit to saved.qty
    val perPack = unit.baseQty.toLong().coerceAtLeast(1L)
    val guess = if (row.suggestedBase > 0L) (row.suggestedBase + perPack - 1L) / perPack else 1L
    return unit to guess.coerceAtLeast(1L)
}

/** "3 Box (1 Box = 100 Tablet)". The bracket shows how the unit relates to the smallest one. */
private fun orderLine(p: Product, unit: ProductUnit, qty: Long): String {
    val base = p.units.first()
    val relation = if (unit.baseQty > 1) " (1 ${unit.name} = ${unit.baseQty} ${base.name})" else ""
    return "$qty ${unit.name}$relation"
}

/**
 * What to order. A product is on the list when it has reached its reorder level, or, if it has no
 * reorder level, when it is completely out of stock. The person can also add any registered product,
 * remove any, and choose the unit and quantity to order for each one.
 */
@Composable
fun ReorderScreen(
    catalog: Catalog,
    batches: List<StockBatch>?,
    reader: InventoryReader,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val thisMonth = remember { today.toString().take(7) }
    val lastMonth = remember { today.minusMonths(1).toString().take(7) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var choices by remember { mutableStateOf(ReorderStore.load(context)) }
    var showAdd by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var confirmRefresh by remember { mutableStateOf(false) }
    val coverPrefs = remember { context.getSharedPreferences("reorder_cover_${FacilityScope.facilityId}", Context.MODE_PRIVATE) }
    var cover by remember { mutableStateOf(coverPrefs.getInt("reorder_cover", 30)) }
    var query by remember { mutableStateOf("") }

    fun update(next: ReorderChoices) {
        choices = next
        ReorderStore.save(context, next)
    }

    val thisStats by produceState<List<ProductStat>?>(null, reader) {
        reader.monthStatsFlow(thisMonth).collect { value = it }
    }
    val lastStats by produceState<List<ProductStat>?>(null, reader) {
        reader.monthStatsFlow(lastMonth).collect { value = it }
    }
    val ready = batches != null && thisStats != null && lastStats != null && catalog.loaded

    // Everything that qualifies by itself, before anything was removed by hand.
    val qualifying = remember(catalog.products, batches, thisStats, lastStats, cover) {
        if (!ready) emptyList() else {
            val prevHasData = lastStats.orEmpty().isNotEmpty()
            val daysObserved = today.dayOfMonth + if (prevHasData) today.minusMonths(1).lengthOfMonth() else 0
            val sold = (thisStats.orEmpty() + lastStats.orEmpty()).groupBy { it.productId }
                .mapValues { (_, s) -> s.sumOf { it.unitsSoldBase } }
            val sellable = batches.orEmpty().filter { !isExpired(it.expiryDateMillis, today) }
                .groupBy { it.productId }.mapValues { (_, l) -> l.sumOf { it.remainingQuantity } }
            catalog.products.filter { it.active && it.units.isNotEmpty() }.map { p ->
                val onHand = sellable[p.id] ?: 0L
                val level = p.reorderLevel.toLong()
                val qualifies = if (level > 0L) onHand <= level else onHand <= 0L
                val suggested = suggestedReorderBase(sold[p.id] ?: 0L, daysObserved, onHand, cover, level)
                Triple(ReorderRow(p, onHand, false, suggested, sold[p.id] ?: 0L, daysObserved), qualifies, p.id)
            }
        }
    }
    val qualifyingIds = remember(qualifying) { qualifying.filter { it.second }.map { it.third }.toSet() }

    val rows = remember(qualifying, choices) {
        qualifying.filter { (row, qualifies, id) ->
            (qualifies && id !in choices.removed) || (id in choices.added)
        }.map { (row, qualifies, _) -> ReorderRow(row.product, row.onHandBase, !qualifies, row.suggestedBase, row.soldBase, row.days) }
            .sortedBy { it.product.name.lowercase() }
    }
    // A removed product comes back by itself once it has been restocked and then runs low again.
    LaunchedEffect(qualifyingIds, ready) {
        if (ready && choices.removed.any { it !in qualifyingIds }) {
            update(ReorderChoices(choices.added, choices.removed.filter { it in qualifyingIds }.toSet(), choices.orders))
        }
    }
    val shownRows = remember(rows, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) rows else rows.filter { it.product.name.lowercase().contains(q) || it.product.genericNames.lowercase().contains(q) }
    }
    val removedCount = remember(qualifyingIds, choices) { choices.removed.count { it in qualifyingIds } }

    var showShare by remember { mutableStateOf(false) }
    val dateText = remember { today.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)) }

    fun orderItems(): List<OrderItem> = rows.mapNotNull { r ->
        val (unit, qty) = effectiveOrder(r, choices)
        if (qty <= 0L) null else OrderItem(r.product.name, orderLine(r.product, unit, qty))
    }

    fun shareText() {
        val text = reorderText(currentLetterhead(context), dateText, orderItems())
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Order list")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share order list"))
    }

    fun sharePdf() {
        try {
            val file = ReorderPdf.write(context, currentLetterhead(context), dateText, orderItems())
            ReorderPdf.share(context, file)
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Could not make the PDF.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    Column(modifier.fillMaxSize().background(c.background)) {
        ScreenHeader(
            title = "Reorder list",
            subtitle = if (!ready) null else if (query.isNotBlank()) "${shownRows.size} of ${rows.size} shown" else "${rows.size} to order",
            onBack = onBack,
            actions = {
                InvHeaderPill("Search", enabled = ready) { searching = !searching; if (!searching) query = "" }
                InvHeaderPill("Add", enabled = ready) { showAdd = true }
                InvHeaderPill("Share", enabled = rows.isNotEmpty()) { showShare = true }
            },
        )
        if (!ready) {
            LoadingState()
        } else {
            Column(Modifier.fillMaxSize()) {
                if (searching) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                        FormTextField(query, { query = it }, label = "Search the list")
                    }
                }
                Text(
                    text = "Products that have reached their reorder level, or are completely out of stock when they have no level set. " +
                        "Add any registered product, remove what you do not need, and choose the unit and quantity for each.",
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
                Text(
                    text = "How many days of selling should an order cover? The suggested quantity is worked out from how fast each product sold in the last weeks.",
                    color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(7, 14, 30, 45).forEach { d ->
                        InvChip("$d days", d == cover) { cover = d; coverPrefs.edit().putInt("reorder_cover", d).apply() }
                    }
                }
                TextButton(onClick = { confirmRefresh = true }, modifier = Modifier.padding(start = 12.dp)) {
                    Text("Refresh list", fontWeight = FontWeight.Bold)
                }
                if (rows.isNotEmpty() && shownRows.isEmpty()) {
                    EmptyState(
                        icon = SamilliIcons.Box,
                        title = "No match",
                        message = "Nothing on the list matches \"$query\".",
                    )
                } else if (rows.isEmpty()) {
                    EmptyState(
                        icon = SamilliIcons.Box,
                        title = "Nothing to order",
                        message = "No product has reached its reorder level or run out. Tap Add to put a product on the list.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp + navBottom),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shownRows, key = { it.product.id }) { row ->
                            val (unit, qty) = effectiveOrder(row, choices)
                            ReorderCard(
                                row = row,
                                unit = unit,
                                qty = qty,
                                onUnit = { u ->
                                    update(ReorderChoices(choices.added, choices.removed, choices.orders + (row.product.id to Order(u.name, qty))))
                                },
                                onQty = { q ->
                                    update(ReorderChoices(choices.added, choices.removed, choices.orders + (row.product.id to Order(unit.name, q))))
                                },
                                onRemove = {
                                    val id = row.product.id
                                    update(ReorderChoices(choices.added - id, if (id in qualifyingIds) choices.removed + id else choices.removed, choices.orders - id))
                                },
                            )
                        }
                        if (removedCount > 0) {
                            item {
                                TextButton(onClick = { update(ReorderChoices(choices.added, choices.removed - qualifyingIds, choices.orders)) }) {
                                    Text("Show $removedCount removed")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRefresh) {
        AlertDialog(
            onDismissRequest = { confirmRefresh = false },
            title = { Text("Refresh the list?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "The list goes back to what the rules give: products at their reorder level, or out of stock with no level set. " +
                        "Products you added are taken off, products you removed come back, and the units and quantities you chose are cleared.",
                    color = c.textSecondary, fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    update(ReorderChoices(emptySet(), emptySet(), emptyMap()))
                    searching = false; query = ""
                    confirmRefresh = false
                }) { Text("Refresh", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmRefresh = false }) { Text("Cancel") } },
        )
    }

    if (showShare) {
        AlertDialog(
            onDismissRequest = { showShare = false },
            title = { Text("Share order list as", fontWeight = FontWeight.Bold) },
            text = { Text("PDF has your facility's letterhead and logo and fits A4. Text is one item per line.", color = c.textSecondary, fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { showShare = false; sharePdf() }) { Text("PDF", fontWeight = FontWeight.Bold) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { showShare = false; shareText() }) { Text("Text") }
                    TextButton(onClick = { showShare = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (showAdd) {
        AddProductDialog(
            products = catalog.products.filter { it.active && it.units.isNotEmpty() && rows.none { r -> r.product.id == it.id } },
            onPick = { picked ->
                val ids = picked.map { it.id }.toSet()
                update(ReorderChoices(choices.added + ids, choices.removed - ids, choices.orders))
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }
}

@Composable
private fun AddProductDialog(products: List<Product>, onPick: (List<Product>) -> Unit, onDismiss: () -> Unit) {
    val c = SamilliTheme.colors
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    val shown = remember(products, query) {
        val q = query.trim().lowercase()
        products.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.genericNames.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }.take(80)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add products", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormTextField(query, { query = it }, label = "Search registered products")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selected.isEmpty()) "Tick the products to add" else "${selected.size} selected",
                        color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { shown.forEach { if (it.id !in selected) selected.add(it.id) } }) { Text("Select shown") }
                    if (selected.isNotEmpty()) TextButton(onClick = { selected.clear() }) { Text("Clear") }
                }
                if (shown.isEmpty()) Text("No matching products.", color = c.textSecondary, fontSize = 13.sp)
                Column(Modifier.height(280.dp).verticalScroll(rememberScrollState())) {
                    shown.forEach { p ->
                        val on = p.id in selected
                        Row(
                            Modifier.fillMaxWidth().clickable { if (on) selected.remove(p.id) else selected.add(p.id) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = { if (on) selected.remove(p.id) else selected.add(p.id) })
                            Text(p.name, color = c.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onPick(products.filter { it.id in selected }) }) {
                Text(if (selected.isEmpty()) "Add" else "Add ${selected.size}", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun ReorderCard(
    row: ReorderRow,
    unit: ProductUnit,
    qty: Long,
    onUnit: (ProductUnit) -> Unit,
    onQty: (Long) -> Unit,
    onRemove: () -> Unit,
) {
    val c = SamilliTheme.colors
    val p = row.product
    var text by remember(p.id, row.suggestedBase, unit.name) { mutableStateOf(qty.toString()) }
    SamilliCard(Modifier.fillMaxWidth()) {
        if (row.byHand) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(c.gold, RoundedCornerShape(2.dp)))
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(p.name, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                val detail = if (p.isMedicine) {
                    listOf(p.genericNames, p.strengthText, p.dosageForm).filter { it.isNotBlank() }.joinToString(" · ")
                } else p.type
                if (detail.isNotBlank()) Text(detail, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
            }
            if (row.byHand) {
                Text(
                    "ADDED",
                    color = c.onReorder,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .background(c.gold, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            TextButton(onClick = onRemove) { Text("Remove") }
        }
        val level = p.reorderLevel.toLong()
        val why = when {
            row.onHandBase <= 0L -> "Out of stock" + if (level > 0L) " · reorder level ${formatMixedUnits(level, p.units)}" else ""
            level > 0L && row.onHandBase <= level -> "${formatMixedUnits(row.onHandBase, p.units)} left · reorder level ${formatMixedUnits(level, p.units)}"
            else -> "${formatMixedUnits(row.onHandBase, p.units)} left · added by you"
        }
        Text(why, color = if (row.onHandBase <= 0L) c.urgent else c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
        if (row.days > 0) {
            Text(
                if (row.soldBase > 0L) "Sold ${formatMixedUnits(row.soldBase, p.units)} in the last ${row.days} days"
                else "No sales in the last ${row.days} days. Suggested from the reorder level.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }

        Text("Order in", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            p.units.forEach { u -> InvChip(u.name, u.name == unit.name) { onUnit(u) } }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(110.dp)) {
                FormTextField(
                    value = text,
                    onValueChange = { v ->
                        val digits = v.filter { it.isDigit() }.take(7)
                        text = digits
                        onQty(digits.toLongOrNull() ?: 0L)
                    },
                    label = "Quantity",
                    keyboardType = KeyboardType.Number,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (qty > 0L) orderLine(p, unit, qty) else "Enter a quantity",
                color = c.accentText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
