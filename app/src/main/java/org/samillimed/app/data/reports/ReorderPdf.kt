package org.samillimed.app.data.reports

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.data.receipts.ReceiptSettings
import java.io.File
import java.io.FileOutputStream

/** One line of the order list. */
class OrderItem(val name: String, val order: String)

/** The facility's name and logo for the top of a printed page. */
class Letterhead(val name: String, val contact: String, val logo: Bitmap?, val color: Int)

fun currentLetterhead(context: Context): Letterhead {
    ReceiptSettings.load(context)
    val name = Brand.name.ifBlank { ReceiptSettings.businessName }
    val po = Brand.poBox.trim().let {
        if (it.isBlank()) "" else if (it.contains("box", ignoreCase = true)) it else "P.O. Box $it"
    }
    val street = Brand.street.trim().ifBlank { ReceiptSettings.address.trim() }
    val phone = Brand.phone.trim().ifBlank { ReceiptSettings.phone.trim() }
    val email = Brand.email.trim()
    val addressLine = listOf(po, street).filter { it.isNotBlank() }.joinToString("  ·  ")
    val contactLine = listOf(email, phone).filter { it.isNotBlank() }.joinToString("  ·  ")
    val contact = listOf(addressLine, contactLine).filter { it.isNotBlank() }.joinToString("\n")
    val color = runCatching { Color.parseColor(Brand.primaryHex) }.getOrDefault(0xFF1F2A24.toInt())
    return Letterhead(name, contact, Brand.logo?.asAndroidBitmap(), color)
}

/** Text version: the same heading as the PDF, one item per line. */
fun reorderText(head: Letterhead, dateText: String, items: List<OrderItem>): String = buildString {
    if (head.name.isNotBlank()) append(head.name.uppercase()).append('\n')
    if (head.contact.isNotBlank()) append(head.contact).append('\n')
    append("REORDER LIST  ·  ").append(dateText).append('\n')
    append("----------------------------------------\n")
    items.forEach { append("• ${it.name}: ${it.order}\n") }
}

/**
 * An A4 order list with the facility's letterhead. Items run down a column; when they do not fit one
 * page in one column, two and then three equal columns are tried, and only then a second page.
 */
object ReorderPdf {
    private const val W = 595
    private const val H = 842
    private const val M = 36f
    private const val GAP = 18f
    private const val FOOTER = 26f

    private val ink = 0xFF1F2A24.toInt()
    private val grey = 0xFF6B746F.toInt()

    private fun paint(size: Float, bold: Boolean, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun layout(text: String, p: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(20))
            .setAlignment(align).setIncludePad(false).build()

    private class Placed(val item: OrderItem, val nameLayout: StaticLayout, val orderLayout: StaticLayout, val height: Float)

    private fun place(items: List<OrderItem>, colWidth: Int): List<Placed> {
        val np = paint(10f, true, ink)
        val op = paint(9f, false, grey)
        return items.map {
            val n = layout(it.name, np, colWidth)
            val o = layout(it.order, op, colWidth)
            Placed(it, n, o, n.height + 2f + o.height + 9f)
        }
    }

    /** pages -> columns -> items */
    private fun flow(placed: List<Placed>, cols: Int, firstTop: Float, laterTop: Float): List<List<List<Placed>>> {
        val pages = mutableListOf<MutableList<MutableList<Placed>>>()
        var page = mutableListOf<MutableList<Placed>>(mutableListOf())
        pages.add(page)
        var top = firstTop
        var y = top
        val bottom = H - M - FOOTER
        for (p in placed) {
            if (y + p.height > bottom && page.last().isNotEmpty()) {
                if (page.size < cols) {
                    page.add(mutableListOf())
                } else {
                    page = mutableListOf(mutableListOf())
                    pages.add(page)
                    top = laterTop
                }
                y = top
            }
            page.last().add(p)
            y += p.height
        }
        return pages
    }

    fun write(context: Context, head: Letterhead, dateText: String, items: List<OrderItem>): File {
        val content = W - 2 * M
        // Header heights: the first page carries the full letterhead.
        val logoH = if (head.logo != null) 56f else 0f
        val contactLines = if (head.contact.isBlank()) 0 else head.contact.lines().size
        val firstTop = M + maxOf(logoH, 44f + contactLines * 11f) + 52f
        val laterTop = M + 40f

        var chosen = 3
        var colWidth = ((content - GAP * 2) / 3).toInt()
        var pages = flow(place(items, colWidth), 3, firstTop, laterTop)
        for (cols in 1..3) {
            val w = ((content - GAP * (cols - 1)) / cols).toInt()
            val trial = flow(place(items, w), cols, firstTop, laterTop)
            if (trial.size == 1) { chosen = cols; colWidth = w; pages = trial; break }
            if (cols == 3) { chosen = 3; colWidth = w; pages = trial }
        }

        val doc = PdfDocument()
        pages.forEachIndexed { index, columns ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, index + 1).create())
            val canvas = page.canvas
            if (index == 0) drawLetterhead(canvas, head, dateText, content) else drawCompactHeader(canvas, head, dateText, content)
            var x = M
            columns.forEach { col ->
                var y = if (index == 0) firstTop else laterTop
                col.forEach { p ->
                    canvas.save(); canvas.translate(x, y); p.nameLayout.draw(canvas); canvas.restore()
                    canvas.save(); canvas.translate(x, y + p.nameLayout.height + 2f); p.orderLayout.draw(canvas); canvas.restore()
                    y += p.height
                }
                x += colWidth + GAP
                if (chosen > 1) {
                    val lp = Paint().apply { color = 0xFFD9DED9.toInt(); strokeWidth = 0.6f }
                    if (col !== columns.last()) canvas.drawLine(x - GAP / 2, if (index == 0) firstTop else laterTop, x - GAP / 2, H - M - FOOTER, lp)
                }
            }
            val fp = paint(8f, false, grey)
            val footer = "Page ${index + 1} of ${pages.size}"
            canvas.drawText(footer, W / 2f - fp.measureText(footer) / 2f, H - M + 4f, fp)
            doc.finishPage(page)
        }

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.startsWith("reorder-")) it.delete() }
        val file = File(dir, "reorder-${dateText.replace(' ', '-')}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawLetterhead(canvas: Canvas, head: Letterhead, dateText: String, content: Float) {
        var textX = M
        val top = M
        val logo = head.logo
        if (logo != null) {
            val h = 56f
            val w = h * logo.width / logo.height.coerceAtLeast(1)
            canvas.drawBitmap(logo, null, android.graphics.RectF(M, top, M + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            textX = M + w + 12f
        }
        val nameWidth = (W - M - textX - 150f).toInt()
        val name = head.name.ifBlank { "Reorder list" }
        val nl = layout(name, paint(18f, true, head.color), nameWidth)
        val cl = if (head.contact.isNotBlank()) layout(head.contact, paint(9f, false, grey), nameWidth) else null
        val blockH = nl.height + (cl?.let { it.height + 3f } ?: 0f)
        val headH = maxOf(if (logo != null) 56f else 44f, blockH)
        val y0 = top + (headH - blockH) / 2f
        canvas.save(); canvas.translate(textX, y0); nl.draw(canvas); canvas.restore()
        if (cl != null) {
            canvas.save(); canvas.translate(textX, y0 + nl.height + 3f); cl.draw(canvas); canvas.restore()
        }
        // Right side: what this page is and when.
        val rp = paint(12f, true, ink)
        val title = "REORDER LIST"
        canvas.drawText(title, W - M - rp.measureText(title), top + 16f, rp)
        val dp = paint(10f, false, grey)
        canvas.drawText(dateText, W - M - dp.measureText(dateText), top + 32f, dp)
        val ruleY = top + headH + 12f
        val rule = Paint().apply { color = head.color; strokeWidth = 1.6f }
        canvas.drawLine(M, ruleY, W - M, ruleY, rule)
    }

    private fun drawCompactHeader(canvas: Canvas, head: Letterhead, dateText: String, content: Float) {
        val p = paint(10f, true, head.color)
        val left = "${head.name.ifBlank { "Reorder list" }} · Reorder list (continued)"
        canvas.drawText(left, M, M + 12f, p)
        val dp = paint(9f, false, grey)
        canvas.drawText(dateText, W - M - dp.measureText(dateText), M + 12f, dp)
        val rule = Paint().apply { color = head.color; strokeWidth = 1f }
        canvas.drawLine(M, M + 22f, W - M, M + 22f, rule)
    }

    /** Opens the share sheet with the PDF attached. */
    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Reorder list")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share order list").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
