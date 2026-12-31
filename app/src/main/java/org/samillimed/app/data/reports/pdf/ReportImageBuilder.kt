package org.samillimed.app.data.reports.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.data.catalog.Catalog
import org.samillimed.app.data.catalog.formatKsh
import org.samillimed.app.data.inventory.PaymentMethod
import org.samillimed.app.data.inventory.formatMixedUnits
import org.samillimed.app.data.reports.Letterhead
import org.samillimed.app.data.reports.buildInsights
import org.samillimed.app.data.reports.changePercent
import org.samillimed.app.data.reports.comparisonLabel
import org.samillimed.app.data.reports.dailySeries
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * A one-page picture of the period, sized for WhatsApp (1080 pixels wide). It carries the facility
 * colours and logo, the key figures, daily sales, how clients paid, the best sellers and a few
 * observations. Costs and profit are left out unless the person may see them.
 */
class ReportImageBuilder(
    private val context: Context,
    private val head: Letterhead,
    private val data: ReportData,
    private val catalog: Catalog,
    private val showCosts: Boolean,
    private val canExpenses: Boolean,
) {
    private val w = 1080
    private val m = 56f
    private val cw = w - 2 * m

    private val ink = 0xFF16201B.toInt()
    private val grey = 0xFF59635D.toInt()
    private val hair = 0xFFD5DAD6.toInt()
    private val tint = 0xFFF2F5F2.toInt()
    private val good = 0xFF1E7B4A.toInt()
    private val bad = 0xFFB3261E.toInt()

    private fun lum(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
    private fun darkTo(color: Int, maxLum: Double): Int {
        var c = color
        repeat(12) { if (lum(c) > maxLum) c = Color.rgb((Color.red(c) * 0.85).toInt(), (Color.green(c) * 0.85).toInt(), (Color.blue(c) * 0.85).toInt()) }
        return c
    }

    private val primary = head.color
    private val band = darkTo(head.color, 0.30)
    private val accent = darkTo(runCatching { Color.parseColor(Brand.accentHex) }.getOrDefault(0xFFB8862B.toInt()), 0.55)
    private val palette = listOf(primary, accent, 0xFF4E7C8C.toInt(), 0xFFB5651D.toInt(), 0xFF7A5C99.toInt())

    private fun tp(size: Float, bold: Boolean = false, color: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int, wd: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = wd }
    private fun fit(text: String, p: TextPaint, width: Float) = TextUtils.ellipsize(text, p, width.coerceAtLeast(10f), TextUtils.TruncateAt.END).toString()
    private fun layout(text: String, p: TextPaint, width: Float) =
        StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt().coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()

    private fun compact(cents: Long): String {
        val v = cents / 100.0
        return when {
            v >= 1_000_000 -> String.format(Locale.US, "%.1fM", v / 1_000_000)
            v >= 10_000 -> String.format(Locale.US, "%.0fk", v / 1000)
            v >= 1_000 -> String.format(Locale.US, "%.1fk", v / 1000)
            else -> String.format(Locale.US, "%.0f", v)
        }
    }

    private fun niceCeil(v: Long): Long {
        if (v <= 0L) return 100L
        val d = v.toDouble()
        val mag = 10.0.pow(floor(log10(d)))
        val n = d / mag
        val step = when { n <= 1.0 -> 1.0; n <= 2.0 -> 2.0; n <= 2.5 -> 2.5; n <= 5.0 -> 5.0; else -> 10.0 }
        return ceil(step * mag).toLong()
    }

    private fun lightLogo(b: Bitmap): Boolean {
        var sum = 0.0; var count = 0
        val sx = max(1, b.width / 24); val sy = max(1, b.height / 24)
        var x = 0
        while (x < b.width) { var yy = 0; while (yy < b.height) { val px = b.getPixel(x, yy); if (Color.alpha(px) > 128) { sum += lum(px); count++ }; yy += sy }; x += sx }
        return count > 0 && sum / count > 0.6
    }

    private lateinit var c: Canvas
    private var y = 0f

    private fun section(text: String) {
        y += 34f
        c.drawRect(m, y, m + 8f, y + 34f, fill(accent))
        c.drawText(text, m + 22f, y + 28f, tp(32f, true))
        y += 56f
    }

    private fun header() {
        val h = 210f
        c.drawRect(0f, 0f, w.toFloat(), h, fill(band))
        c.drawRect(0f, h, w.toFloat(), h + 8f, fill(accent))
        var tx = m
        head.logo?.let { logo ->
            val lh = 120f
            val lw = (lh * logo.width / logo.height.coerceAtLeast(1)).coerceAtMost(240f)
            val top = (h - lh) / 2f
            if (!lightLogo(logo)) c.drawRoundRect(RectF(m - 10f, top - 10f, m + lw + 10f, top + lh + 10f), 18f, 18f, fill(Color.WHITE))
            c.drawBitmap(logo, null, RectF(m, top, m + lw, top + lh), Paint(Paint.FILTER_BITMAP_FLAG))
            tx = m + lw + 34f
        }
        val nameP = tp(46f, true, Color.WHITE)
        val name = head.name.ifBlank { "SamilliMed" }
        val nl = layout(name, nameP, w - m - tx)
        val sub = tp(30f, false, 0xFFE6ECE8.toInt())
        val period = data.period.title()
        val total = nl.height + 14f + 36f + 8f + 34f
        val top = (h - total) / 2f
        c.save(); c.translate(tx, top); nl.draw(c); c.restore()
        c.drawText("Sales summary", tx, top + nl.height + 14f + 30f, tp(30f, true, 0xFFF3E3B5.toInt()))
        c.drawText(fit(period, sub, w - m - tx), tx, top + nl.height + 14f + 36f + 8f + 28f, sub)
        y = h + 8f + 10f
    }

    private class Tile(val label: String, val value: String, val change: Double?, val goodWhenUp: Boolean = true, val sub: String? = null)

    private fun tiles(list: List<Tile>) {
        val cols = 3; val gap = 20f
        val tw = (cw - gap * (cols - 1)) / cols
        val th = 150f
        val cmp = data.period.comparisonLabel()
        list.chunked(cols).forEach { row ->
            row.forEachIndexed { i, t ->
                val x = m + i * (tw + gap)
                c.drawRoundRect(RectF(x, y, x + tw, y + th), 16f, 16f, fill(tint))
                c.drawRect(x, y + 18f, x + 7f, y + th - 18f, fill(accent))
                c.drawText(fit(t.label, tp(24f, false, grey), tw - 36f), x + 24f, y + 38f, tp(24f, false, grey))
                var size = 42f
                val vp = tp(size, true)
                while (vp.measureText(t.value) > tw - 40f && size > 20f) { size -= 1f; vp.textSize = size }
                c.drawText(t.value, x + 24f, y + 88f, vp)
                if (t.change != null) {
                    val up = t.change >= 0.0
                    val col = if (up == t.goodWhenUp) good else bad
                    val txt = (if (up) "▲ +" else "▼ −") + String.format(Locale.US, "%.0f", kotlin.math.abs(t.change)) + "% " + cmp
                    c.drawText(fit(txt, tp(20f, true, col), tw - 36f), x + 24f, y + 126f, tp(20f, true, col))
                } else if (t.sub != null) {
                    c.drawText(fit(t.sub, tp(20f, false, grey), tw - 36f), x + 24f, y + 126f, tp(20f, false, grey))
                }
            }
            y += th + gap
        }
    }

    private fun dailyChart() {
        val series = dailySeries(data.summaries, data.period.from, data.period.to)
        val h = 380f
        val left = m + 90f; val right = m + cw
        val top = y + 16f; val bottom = y + h - 44f
        val maxV = series.maxOfOrNull { it.second } ?: 0L
        val peak = niceCeil(maxV)
        val axis = tp(22f, false, grey)
        for (i in 0..4) {
            val gy = bottom - (bottom - top) * i / 4f
            c.drawLine(left, gy, right, gy, stroke(if (i == 0) grey else hair, if (i == 0) 2f else 1.2f))
            val lab = compact(peak * i / 4)
            c.drawText(lab, left - 10f - axis.measureText(lab), gy + 8f, axis)
        }
        val n = series.size.coerceAtLeast(1)
        val slot = (right - left) / n
        val bw = (slot * 0.7f).coerceAtMost(46f)
        val every = max(1, ceil(44f / slot).toInt())
        series.forEachIndexed { i, (d, v) ->
            val bx = left + slot * i + (slot - bw) / 2f
            val bh = (bottom - top) * v.coerceAtLeast(0L) / peak.toFloat()
            val isMax = v == maxV && v > 0L
            if (bh > 0f) c.drawRect(bx, bottom - bh, bx + bw, bottom, fill(if (isMax) accent else primary))
            if (i % every == 0) {
                val lab = d.dayOfMonth.toString()
                c.drawText(lab, bx + bw / 2f - axis.measureText(lab) / 2f, bottom + 30f, axis)
            }
            if (isMax) {
                val vp = tp(23f, true, accent); val vt = compact(v)
                c.drawText(vt, bx + bw / 2f - vp.measureText(vt) / 2f, bottom - bh - 8f, vp)
            }
        }
        val selling = series.filter { it.second > 0L }
        if (selling.size > 1) {
            val avg = selling.sumOf { it.second } / selling.size
            val ay = bottom - (bottom - top) * avg / peak.toFloat()
            val dash = stroke(bad, 2.4f).apply { pathEffect = DashPathEffect(floatArrayOf(12f, 9f), 0f) }
            c.drawLine(left, ay, right, ay, dash)
            c.drawText("avg ${compact(avg)}", right - 130f, ay - 8f, tp(22f, true, bad))
        }
        y += h + 22f
        val best = selling.maxByOrNull { it.second }
        if (best != null) {
            val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
            c.drawText("Best day: ${best.first.format(fmt)}  ·  ${formatKsh(best.second)}", m, y + 6f, tp(26f, false, ink))
            y += 22f
        }
    }

    private fun payments() {
        val p = data.totals.payments.filter { it.value > 0L }.entries.sortedByDescending { it.value }
        val total = p.sumOf { it.value }
        if (total <= 0L) { c.drawText("No payments in this period.", m, y + 28f, tp(26f, false, grey)); y += 50f; return }
        var x = m
        val barH = 46f
        p.forEachIndexed { i, e ->
            val seg = cw * e.value / total
            c.drawRect(x, y, x + seg, y + barH, fill(palette[i % palette.size]))
            x += seg
        }
        y += barH + 52f
        p.forEachIndexed { i, e ->
            c.drawRect(m, y - 20f, m + 22f, y + 2f, fill(palette[i % palette.size]))
            c.drawText(PaymentMethod.label(e.key), m + 38f, y, tp(28f))
            val share = String.format(Locale.US, "%.0f%%", e.value * 100.0 / total)
            val sp = tp(28f, false, grey)
            c.drawText(share, m + cw - sp.measureText(share), y, sp)
            val ap = tp(28f, true)
            val at = formatKsh(e.value)
            c.drawText(at, m + cw - 110f - ap.measureText(at), y, ap)
            y += 44f
        }
    }

    private fun topSellers() {
        val top = data.stats.sortedByDescending { it.saleCents }.take(5)
        if (top.isEmpty()) { c.drawText("No product sales in this period.", m, y + 28f, tp(26f, false, grey)); y += 50f; return }
        val peak = top.first().saleCents.coerceAtLeast(1L)
        top.forEachIndexed { i, s ->
            val units = catalog.products.firstOrNull { it.id == s.productId }?.let { formatMixedUnits(s.unitsSoldBase, it.units) } ?: s.unitsSoldBase.toString()
            c.drawText(fit("${i + 1}. ${s.productName}", tp(28f, true), cw - 220f), m, y + 26f, tp(28f, true))
            val ap = tp(28f, true); val at = formatKsh(s.saleCents)
            c.drawText(at, m + cw - ap.measureText(at), y + 26f, ap)
            c.drawText(fit(units, tp(22f, false, grey), cw), m, y + 56f, tp(22f, false, grey))
            val bw = cw * s.saleCents / peak.toFloat()
            c.drawRoundRect(RectF(m, y + 66f, m + cw, y + 78f), 6f, 6f, fill(tint))
            c.drawRoundRect(RectF(m, y + 66f, m + max(bw, 8f), y + 78f), 6f, 6f, fill(primary))
            y += 100f
        }
    }

    private fun insights() {
        val lines = buildInsights(data.totals, data.summaries)
            .filter { showCosts || !it.startsWith("Stock written off cost") }.take(4)
        lines.forEach { line ->
            val l = layout("•  $line", tp(27f), cw)
            c.save(); c.translate(m, y); l.draw(c); c.restore()
            y += l.height + 14f
        }
    }

    fun build(): File {
        val bmp = Bitmap.createBitmap(w, 3200, Bitmap.Config.ARGB_8888)
        c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        header()
        val t = data.totals; val p = data.previousTotals
        val list = mutableListOf<Tile>()
        list += Tile(if (t.refundCents > 0L) "Net sales" else "Sales", formatKsh(t.salesCents), p?.let { changePercent(t.salesCents, it.salesCents) })
        list += Tile("Bills", t.bills.toString(), p?.let { changePercent(t.bills, it.bills) })
        list += Tile("Average bill", formatKsh(t.averageBillCents), p?.let { changePercent(t.averageBillCents, it.averageBillCents) })
        if (showCosts) {
            list += Tile("Gross profit", formatKsh(t.profitCents), p?.let { changePercent(t.profitCents, it.profitCents) })
            list += Tile("Margin", String.format(Locale.US, "%.1f%%", t.marginPercent), null, sub = "profit ÷ sales")
        } else {
            val svc = if (t.salesCents > 0L) Math.round(t.serviceSalesCents * 100.0 / t.salesCents) else 0L
            list += Tile("Services share", "$svc%", null, sub = "of sales")
        }
        if (canExpenses) list += Tile("Expenses", formatKsh(t.expensesCents), p?.let { changePercent(t.expensesCents, it.expensesCents) }, goodWhenUp = false)
        else list += Tile("Days with sales", data.summaries.count { it.totalSalesCents > 0L }.toString(), null, sub = "of ${data.period.days} days")
        y += 28f
        tiles(list)
        section("Sales day by day"); dailyChart()
        section("How clients paid"); payments()
        section("Best sellers"); topSellers()
        val hasInsights = buildInsights(t, data.summaries).isNotEmpty()
        if (hasInsights) { section("What stands out"); insights() }
        y += 20f
        c.drawLine(m, y, w - m, y, stroke(hair, 1.5f))
        val fp = tp(22f, false, grey)
        c.drawText("${head.name.ifBlank { "SamilliMed" }}  ·  made with SamilliMed", m, y + 36f, fp)
        val end = (y + 64f).toInt().coerceAtMost(bmp.height)
        val out = Bitmap.createBitmap(bmp, 0, 0, w, end)
        bmp.recycle()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name.endsWith(" summary.png")) it.delete() }
        val facility = head.name.ifBlank { "SamilliMed" }.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "SamilliMed" }
        val file = File(dir, "$facility ${data.period.fromKey} to ${data.period.toKey} summary.png")
        FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
        return file
    }
}
