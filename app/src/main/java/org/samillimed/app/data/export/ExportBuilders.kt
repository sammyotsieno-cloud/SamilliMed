package org.samillimed.app.data.export

import android.content.Context
import android.net.Uri
import org.samillimed.app.data.catalog.Product
import org.samillimed.app.data.catalog.ServiceItem
import org.samillimed.app.data.catalog.genericNames
import org.samillimed.app.data.catalog.isLab
import org.samillimed.app.data.catalog.strengthText
import org.samillimed.app.data.finance.Expense
import org.samillimed.app.data.inventory.PaymentMethod
import org.samillimed.app.data.inventory.StockBatch
import org.samillimed.app.data.inventory.batchValueCents
import org.samillimed.app.data.inventory.formatMixedUnits
import org.samillimed.app.data.till.TillCount
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val dayFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun cell(value: String): String {
    var v = value.replace("\r", " ").replace("\n", " ").trim()
    if (v.isNotEmpty() && v[0] in "=+-@") v = "'$v"
    return if (v.any { it == ',' || it == '"' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
}

private fun row(cells: List<String>): String = cells.joinToString(",") { cell(it) } + "\r\n"
private fun money(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()
private fun dayOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dayFormat)
private fun timeOf(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFormat)

fun productsSheet(products: List<Product>): String {
    val out = StringBuilder()
    out.append(row(listOf("Product", "Type", "Generic names", "Strengths", "Dosage form", "Brand", "Packaging", "Reorder level (smallest unit)", "Tracks expiry", "Active", "Description")))
    products.sortedBy { it.name.lowercase() }.forEach { p ->
        out.append(
            row(
                listOf(
                    p.name, p.type, p.genericNames, p.strengthText, p.dosageForm, p.brandName,
                    p.units.joinToString("; ") { "${it.name}=${it.baseQty}" },
                    p.reorderLevel.toString(),
                    if (p.trackExpiry) "Yes" else "No",
                    if (p.active) "Yes" else "No",
                    p.description,
                ),
            ),
        )
    }
    return out.toString()
}

fun servicesSheet(services: List<ServiceItem>): String {
    val out = StringBuilder()
    out.append(row(listOf("Name", "Kind", "Category", "Department", "Specimen", "Price (KSh)", "Active", "Notes")))
    services.sortedBy { it.name.lowercase() }.forEach { s ->
        out.append(
            row(
                listOf(
                    s.name, if (s.isLab) "Lab test" else "Service", s.category, s.department, s.specimen,
                    if (s.priceCents > 0L) money(s.priceCents) else "",
                    if (s.active) "Yes" else "No", s.notes,
                ),
            ),
        )
    }
    return out.toString()
}

fun stockSheet(batches: List<StockBatch>, products: List<Product>): String {
    val byId = products.associateBy { it.id }
    val out = StringBuilder()
    out.append(row(listOf("Product", "Batch number", "Expiry date", "Left (boxes, strips, tablets)", "Left (smallest unit)", "Received (smallest unit)", "Cost per pack (KSh)", "Value at cost (KSh)", "Received on")))
    batches.sortedWith(compareBy({ it.productNameSnapshot.lowercase() }, { it.expiryDateMillis ?: Long.MAX_VALUE })).forEach { b ->
        val units = byId[b.productId]?.units.orEmpty()
        out.append(
            row(
                listOf(
                    b.productNameSnapshot, b.batchNumber, b.expiryDateMillis?.let { dayOf(it) }.orEmpty(),
                    if (units.isNotEmpty()) formatMixedUnits(b.remainingQuantity, units) else b.remainingQuantity.toString(),
                    b.remainingQuantity.toString(), b.receivedQuantity.toString(),
                    money(b.purchaseCostPerReceivingUnitCents), money(batchValueCents(b)), dayOf(b.receivedAtMillis),
                ),
            ),
        )
    }
    return out.toString()
}

fun itemsSheet(sales: SalesExport): String {
    val bills = sales.bills.associateBy { it.id }
    val out = StringBuilder()
    out.append(row(listOf("Bill", "Date", "Time", "Item", "Kind", "Quantity", "Unit", "Price each (KSh)", "Line total (KSh)", "Cost (KSh)", "Profit (KSh)", "Paid by", "Bill status", "Served by")))
    fun head(billId: String) = bills[billId]
    sales.lines.sortedBy { head(it.dispensingId)?.dispensedAtMillis ?: 0L }.forEach { l ->
        val b = head(l.dispensingId) ?: return@forEach
        out.append(
            row(
                listOf(
                    b.referenceNumber, dayOf(b.dispensedAtMillis), timeOf(b.dispensedAtMillis), l.productNameSnapshot, "Product",
                    l.quantityDispensed.toString(), l.dispensingUnit.unitName, money(l.actualSellingPricePerUnitCents),
                    money(l.totalSaleValueCents), money(l.totalPurchaseCostCents), money(l.grossProfitCents),
                    PaymentMethod.label(b.paymentMethod), b.status, b.createdBy,
                ),
            ),
        )
    }
    sales.serviceLines.sortedBy { head(it.dispensingId)?.dispensedAtMillis ?: 0L }.forEach { l ->
        val b = head(l.dispensingId) ?: return@forEach
        out.append(
            row(
                listOf(
                    b.referenceNumber, dayOf(b.dispensedAtMillis), timeOf(b.dispensedAtMillis), l.serviceNameSnapshot,
                    if (l.departmentSnapshot.equals("Laboratory", ignoreCase = true)) "Lab test" else "Service",
                    l.quantity.toString(), "", money(l.priceCents), money(l.totalCents), "", money(l.totalCents),
                    PaymentMethod.label(b.paymentMethod), b.status, b.createdBy,
                ),
            ),
        )
    }
    return out.toString()
}

fun expensesSheet(expenses: List<Expense>): String {
    val out = StringBuilder()
    out.append(row(listOf("Date", "Category", "Note", "Amount (KSh)", "Paid by", "Status", "Recorded by", "Reason if voided")))
    expenses.sortedBy { it.dateKey }.forEach { e ->
        out.append(row(listOf(e.dateKey, e.category, e.note, money(e.amountCents), PaymentMethod.label(e.paymentMethod), e.status, e.createdBy, e.voidReason)))
    }
    return out.toString()
}

fun tillSheet(counts: List<TillCount>): String {
    val out = StringBuilder()
    out.append(row(listOf("Date", "Time", "Counted by", "Cash at the start (KSh)", "Cash sales (KSh)", "Refunds (KSh)", "Expenses (KSh)", "Should have (KSh)", "Counted (KSh)", "Difference (KSh)", "Taken out (KSh)", "Left in till (KSh)", "Reason")))
    counts.sortedBy { it.createdAtMillis }.forEach { t ->
        out.append(
            row(
                listOf(
                    dayOf(t.createdAtMillis), timeOf(t.createdAtMillis), t.createdBy, money(t.openingCents), money(t.cashSalesCents),
                    money(t.cashRefundsCents), money(t.cashExpensesCents), money(t.expectedCents), money(t.countedCents),
                    money(t.differenceCents), money(t.withdrawnCents), money(t.leftInTillCents), t.note,
                ),
            ),
        )
    }
    return out.toString()
}

/** Saves several sheets into one zip file. Returns false when the file could not be written. */
fun writeZipToUri(context: Context, uri: Uri, files: Map<String, String>): Boolean = runCatching {
    context.contentResolver.openOutputStream(uri)?.use { raw ->
        ZipOutputStream(raw.buffered()).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    } != null
}.getOrDefault(false)
