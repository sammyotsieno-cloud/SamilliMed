package org.samillimed.app.data.reports.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.data.catalog.Catalog
import org.samillimed.app.data.catalog.formatKsh
import org.samillimed.app.data.facility.CurrentUser
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.inventory.PaymentMethod
import org.samillimed.app.data.inventory.formatMixedUnits
import org.samillimed.app.data.reports.Letterhead
import org.samillimed.app.data.reports.ProductStat
import org.samillimed.app.data.reports.buildInsights
import org.samillimed.app.data.reports.changePercent
import org.samillimed.app.data.reports.comparisonLabel
import org.samillimed.app.data.reports.dailySeries
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Draws a report as an A4 PDF: a letterhead band in the facility's colours, key figures, charts
 * and tables. Cost and profit amounts are left out for people who may not see costs.
 */
class ReportPdfBuilder(
    private val context: Context,
    private val head: Letterhead,
    private val scope: ReportScope,
    private val data: ReportData,
    private val catalog: Catalog,
    private val showCosts: Boolean,
    private val canExpenses: Boolean,
) {
    private val landscape = scope.landscape
    private val pw = if (landscape) 842 else 595
    private val ph = if (landscape) 595 else 842
    private val m = 36f
    private val contentW = pw - 2 * m
    private val bottomLimit = ph - m - 20f

    // ---- colours ------------------------------------------------------------------------------
    private val ink = 0xFF16201B.toInt()
    private val grey = 0xFF59635D.toInt()
    private val hair = 0xFFD5DAD6.toInt()
    private val tint = 0xFFF2F5F2.toInt()
    private val good = 0xFF1E7B4A.toInt()
    private val bad = 0xFFB3261E.toInt()

    private fun lum(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
    private fun darkTo(color: Int, maxLum: Double): Int {
        var c = color
        repeat(12) {
            if (lum(c) > maxLum) c = Color.rgb((Color.red(c) * 0.85).toInt(), (Color.green(c) * 0.85).toInt(), (Color.blue(c) * 0.85).toInt())
        }
        return c
    }

    private val primary = head.color
    private val band = darkTo(head.color, 0.30)
    private val accent = darkTo(runCatching { Color.parseColor(Brand.accentHex) }.getOrDefault(0xFFB8862B.toInt()), 0.55)
    private val palette = listOf(primary, accent, 0xFF4E7C8C.toInt(), 0xFFB5651D.toInt(), 0xFF6B8E23.toInt(), 0xFF7A5C99.toInt(), 0xFF2A9D8F.toInt(), 0xFF9AA5A0.toInt())

    // ---- document state -----------------------------------------------------------------------
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas = Canvas()
    private var pageNo = 0
    private var y = 0f
    private var repeatHeader: List<Col>? = null

    private val title = scope.name.ifBlank { "Report" }
    private val now = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault()))

    private fun tp(size: Float, bold: Boolean = false, color: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    private fun stroke(color: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = w }

    private fun fit(text: String, paint: TextPaint, width: Float): String =
        TextUtils.ellipsize(text, paint, width.coerceAtLeast(10f), TextUtils.TruncateAt.END).toString()

    private fun layout(text: String, paint: TextPaint, width: Float) =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(20))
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
        val step = when {
            n <= 1.0 -> 1.0
            n <= 2.0 -> 2.0
            n <= 2.5 -> 2.5
            n <= 5.0 -> 5.0
            else -> 10.0
        }
        return ceil(step * mag).toLong()
    }

    private fun lightLogo(b: Bitmap): Boolean {
        var sum = 0.0
        var count = 0
        val stepX = max(1, b.width / 24)
        val stepY = max(1, b.height / 24)
        var xx = 0
        while (xx < b.width) {
            var yy = 0
            while (yy < b.height) {
                val px = b.getPixel(xx, yy)
                if (Color.alpha(px) > 128) { sum += lum(px); count++ }
                yy += stepY
            }
            xx += stepX
        }
        return count > 0 && sum / count > 0.6
    }

    // ---- pages --------------------------------------------------------------------------------
    private fun startPage() {
        finishPage()
        pageNo++
        val p = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
        page = p
        canvas = p.canvas
        y = if (pageNo == 1) drawFirstHeader() else drawContinuationHeader()
        repeatHeader?.let { drawTableHeader(it) }
    }

    private fun finishPage() {
        val p = page ?: return
        canvas.drawLine(m, ph - m - 8f, pw - m, ph - m - 8f, stroke(hair, 0.6f))
        val fp = tp(7.5f, false, grey)
        val who = CurrentUser.displayName(FacilityScope.auth().currentUser?.email)
        canvas.drawText("Prepared by $who  ·  $now  ·  SamilliMed", m, ph - m + 4f, fp)
        val label = "Page $pageNo"
        canvas.drawText(label, pw - m - fp.measureText(label), ph - m + 4f, fp)
        doc.finishPage(p)
        page = null
    }

    private fun ensure(h: Float) {
        if (page == null || y + h > bottomLimit) startPage()
    }

    private fun drawFirstHeader(): Float {
        val bandH = 86f
        canvas.drawRect(0f, 0f, pw.toFloat(), bandH, fill(band))
        canvas.drawRect(0f, bandH, pw.toFloat(), bandH + 4f, fill(accent))
        var textX = m
        val logo = head.logo
        if (logo != null) {
            val h = 54f
            val w = (h * logo.width / logo.height.coerceAtLeast(1)).coerceAtMost(120f)
            val top = (bandH - h) / 2f
            if (!lightLogo(logo)) {
                canvas.drawRoundRect(RectF(m - 5f, top - 5f, m + w + 5f, top + h + 5f), 8f, 8f, fill(Color.WHITE))
            }
            canvas.drawBitmap(logo, null, RectF(m, top, m + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            textX = m + w + 16f
        }
        val rightW = if (landscape) 230f else 170f
        val nameW = pw - m - textX - rightW - 10f
        val nameP = tp(19f, true, Color.WHITE)
        val name = head.name.ifBlank { "SamilliMed" }
        val nl = layout(name, nameP, nameW)
        val cl = if (head.contact.isNotBlank()) layout(head.contact, tp(8.5f, false, 0xFFE6ECE8.toInt()), nameW) else null
        val blockH = nl.height + (cl?.let { it.height + 4f } ?: 0f)
        val y0 = (bandH - blockH) / 2f
        canvas.save(); canvas.translate(textX, y0); nl.draw(canvas); canvas.restore()
        if (cl != null) { canvas.save(); canvas.translate(textX, y0 + nl.height + 4f); cl.draw(canvas); canvas.restore() }
        val tp1 = tp(11.5f, true, Color.WHITE)
        val t = title.uppercase()
        canvas.drawText(fit(t, tp1, rightW), pw - m - min(tp1.measureText(t), rightW), 34f, tp1)
        val pp = tp(9.5f, false, Color.WHITE)
        val per = data.period.title()
        canvas.drawText(fit(per, pp, rightW), pw - m - min(pp.measureText(per), rightW), 50f, pp)
        val gp = tp(8f, false, 0xFFD9E2DD.toInt())
        val gen = "Generated $now"
        canvas.drawText(gen, pw - m - gp.measureText(gen), 65f, gp)
        return bandH + 4f + 20f
    }

    private fun drawContinuationHeader(): Float {
        val p = tp(9.5f, true, primary)
        canvas.drawText("${head.name.ifBlank { "SamilliMed" }}  ·  $title (continued)", m, m + 4f, p)
        val dp = tp(9f, false, grey)
        val per = data.period.title()
        canvas.drawText(per, pw - m - dp.measureText(per), m + 4f, dp)
        canvas.drawLine(m, m + 12f, pw - m, m + 12f, stroke(accent, 1.6f))
        return m + 28f
    }

    // ---- building blocks ----------------------------------------------------------------------
    private fun sectionTitle(text: String, keepWith: Float = 150f) {
        ensure(keepWith)
        y += 6f
        canvas.drawRect(m, y, m + 4f, y + 15f, fill(accent))
        canvas.drawText(text, m + 11f, y + 12f, tp(13f, true, ink))
        y += 24f
    }

    private fun subTitle(text: String) {
        ensure(60f)
        canvas.drawText(text, m, y + 9f, tp(9.5f, true, primary))
        y += 17f
    }

    private fun note(text: String, color: Int = grey, size: Float = 9f) {
        val l = layout(text, tp(size, false, color), contentW)
        ensure(l.height + 4f)
        canvas.save(); canvas.translate(m, y); l.draw(canvas); canvas.restore()
        y += l.height + 4f
    }

    private class Tile(val label: String, val value: String, val change: Double?, val goodWhenUp: Boolean = true, val sub: String? = null)

    private fun tiles(list: List<Tile>) {
        val cols = if (landscape) 6 else 4
        val gap = 8f
        val tw = (contentW - gap * (cols - 1)) / cols
        val th = 58f
        val cmp = data.period.comparisonLabel()
        list.chunked(cols).forEach { row ->
            ensure(th + gap)
            row.forEachIndexed { i, t ->
                val x = m + i * (tw + gap)
                canvas.drawRoundRect(RectF(x, y, x + tw, y + th), 6f, 6f, fill(tint))
                canvas.drawRect(x, y + 6f, x + 3f, y + th - 6f, fill(accent))
                canvas.drawText(fit(t.label, tp(8f, false, grey), tw - 14f), x + 10f, y + 15f, tp(8f, false, grey))
                var size = 15f
                val vp = tp(size, true, ink)
                while (vp.measureText(t.value) > tw - 16f && size > 8f) { size -= 0.5f; vp.textSize = size }
                canvas.drawText(t.value, x + 10f, y + 34f, vp)
                if (t.change != null) {
                    val up = t.change >= 0.0
                    val color = if (up == t.goodWhenUp) good else bad
                    val txt = (if (up) "▲ +" else "▼ −") + String.format(Locale.US, "%.0f", kotlin.math.abs(t.change)) + "% " + cmp
                    canvas.drawText(fit(txt, tp(7f, true, color), tw - 14f), x + 10f, y + 49f, tp(7f, true, color))
                } else if (t.sub != null) {
                    canvas.drawText(fit(t.sub, tp(7f, false, grey), tw - 14f), x + 10f, y + 49f, tp(7f, false, grey))
                }
            }
            y += th + gap
        }
    }

    private fun bullets(lines: List<String>) {
        lines.forEach { line ->
            val l = layout("•  $line", tp(9.5f), contentW - 6f)
            ensure(l.height + 4f)
            canvas.save(); canvas.translate(m + 4f, y); l.draw(canvas); canvas.restore()
            y += l.height + 4f
        }
    }

    private fun barChart(points: List<Pair<String, Long>>, h: Float, fmt: (Long) -> String, avgLabel: Boolean = true) {
        ensure(h + 8f)
        if (points.isEmpty()) return
        val left = m + 38f
        val right = m + contentW
        val top = y + 8f
        val bottom = y + h - 16f
        val maxV = points.maxOf { it.second }
        val peak = niceCeil(maxV)
        val axis = tp(7f, false, grey)
        for (i in 0..4) {
            val gy = bottom - (bottom - top) * i / 4f
            canvas.drawLine(left, gy, right, gy, stroke(if (i == 0) grey else hair, if (i == 0) 0.8f else 0.5f))
            val lab = fmt(peak * i / 4)
            canvas.drawText(lab, left - 4f - axis.measureText(lab), gy + 2.5f, axis)
        }
        val n = points.size
        val slot = (right - left) / n
        val bw = (slot * 0.68f).coerceAtMost(28f)
        val every = max(1, ceil(22f / slot).toInt())
        points.forEachIndexed { i, (lab, v) ->
            val bx = left + slot * i + (slot - bw) / 2f
            val bh = (bottom - top) * v.coerceAtLeast(0L) / peak.toFloat()
            val isMax = v == maxV && v > 0L
            if (bh > 0f) canvas.drawRect(bx, bottom - bh, bx + bw, bottom, fill(if (isMax) accent else primary))
            if (i % every == 0) {
                val lp = tp(7f, false, grey)
                canvas.drawText(lab, bx + bw / 2f - lp.measureText(lab) / 2f, bottom + 11f, lp)
            }
            if (isMax) {
                val vp = tp(7.5f, true, accent)
                val vt = fmt(v)
                canvas.drawText(vt, bx + bw / 2f - vp.measureText(vt) / 2f, bottom - bh - 3f, vp)
            }
        }
        val selling = points.filter { it.second > 0L }
        if (selling.size > 1) {
            val avg = selling.sumOf { it.second } / selling.size
            val ay = bottom - (bottom - top) * avg / peak.toFloat()
            val dash = stroke(bad, 0.9f).apply { pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) }
            canvas.drawLine(left, ay, right, ay, dash)
            if (avgLabel) canvas.drawText("avg ${fmt(avg)}", right - 46f, ay - 3f, tp(7f, true, bad))
        }
        y += h + 4f
    }

    private fun lineChart(points: List<Pair<String, Long>>, h: Float, fmt: (Long) -> String, color: Int = primary) {
        ensure(h + 8f)
        if (points.isEmpty()) return
        val left = m + 38f
        val right = m + contentW
        val top = y + 8f
        val bottom = y + h - 16f
        val peak = niceCeil(points.maxOf { it.second })
        val axis = tp(7f, false, grey)
        for (i in 0..4) {
            val gy = bottom - (bottom - top) * i / 4f
            canvas.drawLine(left, gy, right, gy, stroke(if (i == 0) grey else hair, if (i == 0) 0.8f else 0.5f))
            val lab = fmt(peak * i / 4)
            canvas.drawText(lab, left - 4f - axis.measureText(lab), gy + 2.5f, axis)
        }
        val n = points.size
        val slot = (right - left) / n
        val every = max(1, ceil(22f / slot).toInt())
        val path = Path()
        val area = Path()
        points.forEachIndexed { i, (lab, v) ->
            val px = left + slot * (i + 0.5f)
            val py = bottom - (bottom - top) * v.coerceAtLeast(0L) / peak.toFloat()
            if (i == 0) { path.moveTo(px, py); area.moveTo(px, bottom); area.lineTo(px, py) } else { path.lineTo(px, py); area.lineTo(px, py) }
            if (i == n - 1) { area.lineTo(px, bottom); area.close() }
            if (i % every == 0) {
                val lp = tp(7f, false, grey)
                canvas.drawText(lab, px - lp.measureText(lab) / 2f, bottom + 11f, lp)
            }
        }
        canvas.drawPath(area, fill(Color.argb(40, Color.red(color), Color.green(color), Color.blue(color))))
        canvas.drawPath(path, stroke(color, 1.6f))
        if (n <= 45) points.forEachIndexed { i, (_, v) ->
            val px = left + slot * (i + 0.5f)
            val py = bottom - (bottom - top) * v.coerceAtLeast(0L) / peak.toFloat()
            canvas.drawCircle(px, py, 2f, fill(color))
        }
        y += h + 4f
    }

    private class Slice(val label: String, val value: Long, val amount: String?)

    private fun donut(slices: List<Slice>, centerTop: String, centerBottom: String?) {
        val list = slices.filter { it.value > 0L }
        if (list.isEmpty()) { note("Nothing to show for this period."); return }
        val total = list.sumOf { it.value }.coerceAtLeast(1L)
        val r = 64f
        val blockH = max(2 * r + 16f, list.size * 17f + 10f)
        ensure(blockH)
        val cx = m + r + 8f
        val cy = y + blockH / 2f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        var start = -90f
        list.forEachIndexed { i, s ->
            val sweep = 360f * s.value / total
            canvas.drawArc(rect, start, sweep, true, fill(palette[i % palette.size]))
            start += sweep
        }
        canvas.drawCircle(cx, cy, r * 0.58f, fill(Color.WHITE))
        val c1 = tp(11f, true, ink)
        canvas.drawText(centerTop, cx - c1.measureText(centerTop) / 2f, cy + (if (centerBottom != null) 0f else 4f), c1)
        if (centerBottom != null) {
            val c2 = tp(7.5f, false, grey)
            canvas.drawText(centerBottom, cx - c2.measureText(centerBottom) / 2f, cy + 11f, c2)
        }
        val lx = m + 2 * r + 40f
        val right = m + contentW
        var ly = y + (blockH - list.size * 17f) / 2f + 10f
        list.forEachIndexed { i, s ->
            canvas.drawRect(lx, ly - 8f, lx + 9f, ly + 1f, fill(palette[i % palette.size]))
            val share = String.format(Locale.US, "%.0f%%", s.value * 100.0 / total)
            val sp = tp(9f, false, grey)
            canvas.drawText(share, right - sp.measureText(share), ly, sp)
            var labelRight = right - 44f
            if (s.amount != null) {
                val ap = tp(9f, true, ink)
                canvas.drawText(s.amount, labelRight - ap.measureText(s.amount), ly, ap)
                labelRight -= ap.measureText(s.amount) + 10f
            }
            canvas.drawText(fit(s.label, tp(9f, false, ink), labelRight - (lx + 15f)), lx + 15f, ly, tp(9f, false, ink))
            ly += 17f
        }
        y += blockH + 6f
    }

    private class Bar(val label: String, val value: Double, val text: String)

    private fun hBars(rows: List<Bar>) {
        if (rows.isEmpty()) return
        val peak = rows.maxOf { it.value }.coerceAtLeast(1e-9)
        val labelW = contentW * 0.34f
        val valueW = 130f
        val barLeft = m + labelW + 6f
        val barRight = m + contentW - valueW
        val rowH = 16f
        rows.forEach { r ->
            ensure(rowH)
            canvas.drawText(fit(r.label, tp(8.5f), labelW), m, y + 10f, tp(8.5f))
            val w = (barRight - barLeft) * (r.value.coerceAtLeast(0.0) / peak).toFloat()
            canvas.drawRect(barLeft, y + 2f, barLeft + max(w, 1.5f), y + 11f, fill(primary))
            if (r.text.isNotBlank()) {
                val vp = tp(8.5f, true, ink)
                canvas.drawText(fit(r.text, vp, valueW), m + contentW - min(vp.measureText(r.text), valueW), y + 10f, vp)
            }
            y += rowH
        }
        y += 4f
    }

    private class Col(val title: String, val weight: Float, val right: Boolean = false)

    private fun colRanges(cols: List<Col>): List<Pair<Float, Float>> {
        val total = cols.sumOf { it.weight.toDouble() }.toFloat()
        var x = m
        return cols.map { c ->
            val w = contentW * c.weight / total
            val r = x to x + w
            x += w
            r
        }
    }

    private fun drawTableHeader(cols: List<Col>) {
        canvas.drawRect(m, y, m + contentW, y + 16f, fill(primary))
        val hp = tp(8f, true, Color.WHITE)
        colRanges(cols).forEachIndexed { i, (a, b) ->
            val c = cols[i]
            val t = fit(c.title, hp, b - a - 8f)
            canvas.drawText(t, if (c.right) b - 4f - hp.measureText(t) else a + 4f, y + 11f, hp)
        }
        y += 16f
    }

    private fun beginTable(cols: List<Col>) {
        repeatHeader = cols
        ensure(16f + 28f)
        drawTableHeader(cols)
    }

    private fun endTable() { repeatHeader = null; y += 6f }

    private fun tableRow(cols: List<Col>, cells: List<String>, zebra: Boolean, bold: Boolean = false) {
        ensure(14f)
        if (zebra) canvas.drawRect(m, y, m + contentW, y + 14f, fill(tint))
        val rp = tp(8f, bold, ink)
        colRanges(cols).forEachIndexed { i, (a, b) ->
            val t = fit(cells.getOrElse(i) { "" }, rp, b - a - 8f)
            canvas.drawText(t, if (cols[i].right) b - 4f - rp.measureText(t) else a + 4f, y + 10f, rp)
        }
        y += 14f
    }

    private fun dayBand(left: String, right: String) {
        ensure(30f)
        canvas.drawRect(m, y, m + contentW, y + 16f, fill(Color.argb(46, Color.red(accent), Color.green(accent), Color.blue(accent))))
        val bp = tp(8.5f, true, ink)
        canvas.drawText(left, m + 4f, y + 11.5f, bp)
        canvas.drawText(right, m + contentW - 4f - bp.measureText(right), y + 11.5f, bp)
        y += 16f
    }

    // ---- topics -------------------------------------------------------------------------------
    private val dayLabel = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

    private fun unitsText(s: ProductStat): String =
        catalog.products.firstOrNull { it.id == s.productId }?.let { formatMixedUnits(s.unitsSoldBase, it.units) }
            ?: s.unitsSoldBase.toString()

    private fun summaryTopic() {
        val t = data.totals
        val p = data.previousTotals
        val list = mutableListOf<Tile>()
        list += Tile(if (t.refundCents > 0L) "Net sales" else "Sales", formatKsh(t.salesCents), p?.let { changePercent(t.salesCents, it.salesCents) })
        list += Tile("Bills", t.bills.toString(), p?.let { changePercent(t.bills, it.bills) })
        list += Tile("Average bill", formatKsh(t.averageBillCents), p?.let { changePercent(t.averageBillCents, it.averageBillCents) })
        val svc = if (t.salesCents > 0L) Math.round(t.serviceSalesCents * 100.0 / t.salesCents) else 0L
        list += Tile("Services share", "$svc%", null, sub = "of sales")
        if (showCosts) {
            list += Tile("Gross profit", formatKsh(t.profitCents), p?.let { changePercent(t.profitCents, it.profitCents) })
            list += Tile("Margin", String.format(Locale.US, "%.1f%%", t.marginPercent), null,
                sub = p?.let { "was " + String.format(Locale.US, "%.1f%%", it.marginPercent) })
        }
        if (canExpenses) list += Tile("Expenses", formatKsh(t.expensesCents), p?.let { changePercent(t.expensesCents, it.expensesCents) }, goodWhenUp = false)
        if (showCosts && canExpenses) list += Tile("Net after expenses", formatKsh(t.profitCents - t.expensesCents), null, sub = "profit minus expenses")
        if (t.refundCents > 0L && list.size < 8) list += Tile("Refunds", formatKsh(t.refundCents), null, sub = "${t.refundCount} returns")
        sectionTitle("At a glance", 200f)
        tiles(list.take(8))
        data.previous?.let { note("Compared with ${it.title()}.", grey, 8f) }

        val lines = buildInsights(t, data.summaries)
            .filter { showCosts || !it.startsWith("Stock written off cost") }
            .toMutableList()
        data.stats.maxByOrNull { it.saleCents }?.let { lines.add("Top seller by sales: ${it.productName} (${formatKsh(it.saleCents)}).") }
        if (canExpenses) t.expenseByCategory.maxByOrNull { it.value }?.let {
            if (it.value > 0L) lines.add("Biggest expense: ${it.key} (${formatKsh(it.value)}).")
        }
        if (p != null) changePercent(t.salesCents, p.salesCents)?.let {
            val dir = if (it >= 0) "up" else "down"
            lines.add("Sales are $dir ${String.format(Locale.US, "%.0f", kotlin.math.abs(it))}% on the previous period.")
        }
        if (lines.isNotEmpty()) {
            subTitle("What stands out")
            bullets(lines)
        }
    }

    private fun dayPoints(selector: (org.samillimed.app.data.reports.DailySummary) -> Long): List<Pair<LocalDate, Long>> {
        val map = data.summaries.associate { it.dateKey to selector(it) }
        val out = ArrayList<Pair<LocalDate, Long>>()
        var d = data.period.from
        while (!d.isAfter(data.period.to)) { out.add(d to (map[d.toString()] ?: 0L)); d = d.plusDays(1) }
        return out
    }

    private fun chartForDays(points: List<Pair<LocalDate, Long>>, line: Boolean, fmt: (Long) -> String) {
        val labelled = points.map { it.first.dayOfMonth.toString() to it.second }
        if (line) lineChart(labelled, 150f, fmt) else barChart(labelled, 150f, fmt)
    }

    private fun dailyTopic() {
        sectionTitle("Sales day by day", 220f)
        val series = dailySeries(data.summaries, data.period.from, data.period.to)
        if (series.all { it.second == 0L }) { note("No sales in this period."); return }
        chartForDays(series, scope.dailyChart == CHART_LINE) { compact(it) }
        val selling = series.filter { it.second > 0L }
        val best = selling.maxByOrNull { it.second }
        val worst = selling.minByOrNull { it.second }
        val total = series.sumOf { it.second }
        val parts = mutableListOf("Total ${formatKsh(total)}", "average ${formatKsh(total / selling.size.coerceAtLeast(1))} per selling day")
        best?.let { parts.add("best ${it.first.format(dayLabel)} (${formatKsh(it.second)})") }
        if (selling.size > 1) worst?.let { parts.add("slowest ${it.first.format(dayLabel)} (${formatKsh(it.second)})") }
        note(parts.joinToString("  ·  "), ink, 9f)
        if (data.period.days >= 14) {
            subTitle("Busiest weekdays (average sales per day)")
            val byDow = HashMap<DayOfWeek, MutableList<Long>>()
            series.forEach { (d, v) -> byDow.getOrPut(d.dayOfWeek) { mutableListOf() }.add(v) }
            hBars(DayOfWeek.values().map { dow ->
                val avg = byDow[dow]?.let { if (it.isEmpty()) 0L else it.sum() / it.size } ?: 0L
                Bar(dow.getDisplayName(TextStyle.FULL, Locale.getDefault()), avg.toDouble(), formatKsh(avg))
            })
        }
    }

    private fun profitTopic() {
        sectionTitle("Profit day by day", 220f)
        val series = dayPoints { it.profitCents }
        if (series.all { it.second == 0L }) { note("No profit recorded in this period."); return }
        chartForDays(series, scope.dailyChart == CHART_LINE) { compact(it) }
        val t = data.totals
        val selling = series.filter { it.second != 0L }
        note(
            "Total profit ${formatKsh(t.profitCents)}  ·  average ${formatKsh(t.profitCents / selling.size.coerceAtLeast(1))} per day  ·  margin ${String.format(Locale.US, "%.1f%%", t.marginPercent)}",
            ink, 9f,
        )
        val margin = data.summaries.sortedBy { it.dateKey }.filter { it.totalSalesCents > 0L }
            .map { LocalDate.parse(it.dateKey).dayOfMonth.toString() to Math.round(it.profitCents * 10000.0 / it.totalSalesCents) }
        if (margin.size > 2) {
            subTitle("Margin by day (profit as a share of sales)")
            lineChart(margin, 110f, { String.format(Locale.US, "%.0f%%", it / 100.0) }, accent)
        }
    }

    private fun paymentsTopic() {
        sectionTitle("How clients paid", 170f)
        val p = data.totals.payments.filter { it.value > 0L }.entries.sortedByDescending { it.value }
        val total = p.sumOf { it.value }
        donut(p.map { Slice(PaymentMethod.label(it.key), it.value, formatKsh(it.value)) }, compact(total).let { "KSh $it" }, "received")
        val cash = data.totals.payments[PaymentMethod.CASH] ?: 0L
        val mpesa = data.totals.payments[PaymentMethod.MPESA] ?: 0L
        if (total > 0L) note("Cash ${Math.round(cash * 100.0 / total)}%  ·  M-Pesa ${Math.round(mpesa * 100.0 / total)}%  ·  everything else ${Math.round((total - cash - mpesa) * 100.0 / total)}%.", ink, 9f)
    }

    private fun topTopic() {
        val n = scope.topN.coerceIn(3, 50)
        sectionTitle("Top sellers", 150f)
        val stats = data.stats.filter { it.saleCents > 0L || it.unitsSoldBase > 0L }
        if (stats.isEmpty()) { note("No product sales in this period."); return }
        val modes = scope.ranks().filter { showCosts || it == RANK_QTY }.ifEmpty { listOf(RANK_QTY) }
        modes.forEach { rankBlock(stats, n, it) }
        note("Quantities are counted in each product's own units.", grey, 8f)
    }

    private fun marginOf(s: ProductStat): Double = if (s.saleCents > 0L) s.profitCents * 100.0 / s.saleCents else 0.0

    private fun rankBlock(stats: List<ProductStat>, n: Int, mode: String) {
        val byQty = mode == RANK_QTY
        val byMargin = mode == RANK_MARGIN
        val sorted = when {
            byQty -> stats.sortedByDescending { it.unitsSoldBase }
            byMargin -> stats.filter { it.saleCents > 0L }.sortedByDescending { marginOf(it) }
            else -> stats.sortedByDescending { it.profitCents }
        }
        val top = sorted.take(n)
        val heading = when {
            byQty -> "Top $n by quantity sold"
            byMargin -> "Top $n by profit margin (% of sales)"
            else -> "Top $n by total profit"
        }
        fun pct(s: ProductStat) = String.format(Locale.US, "%.1f%%", marginOf(s))
        fun valueOf(s: ProductStat): Double = when { byQty -> s.unitsSoldBase.toDouble(); byMargin -> marginOf(s); else -> s.profitCents.toDouble() }
        fun textOf(s: ProductStat): String = when { byQty -> unitsText(s); byMargin -> pct(s); else -> formatKsh(s.profitCents) }
        ensure(130f)
        subTitle(heading)
        when (scope.topChart) {
            CHART_PIE -> {
                val shown = top.take(7)
                val rest = sorted.drop(shown.size)
                val slices = shown.map { s -> Slice(s.productName, Math.round(valueOf(s).coerceAtLeast(0.0) * 100), textOf(s)) }.toMutableList()
                val restValue = rest.sumOf { Math.round(valueOf(it).coerceAtLeast(0.0) * 100) }
                if (restValue > 0L) slices += Slice("All others", restValue, null)
                donut(slices, if (byQty) "Quantity" else if (byMargin) "Margin" else "Profit", "share of total")
            }
            CHART_TABLE -> {
                val cols = listOf(Col("#", 0.5f), Col("Product", 4f), Col("Sold", 2f, true), Col("Sales", 1.6f, true), Col("Profit", 1.6f, true), Col("Margin", 1.1f, true))
                beginTable(cols)
                top.forEachIndexed { i, s ->
                    tableRow(cols, listOf((i + 1).toString(), s.productName, unitsText(s), formatKsh(s.saleCents), formatKsh(s.profitCents), pct(s)), i % 2 == 1)
                }
                endTable()
            }
            else -> hBars(top.mapIndexed { i, s -> Bar("${i + 1}. ${s.productName}", valueOf(s), textOf(s)) })
        }
    }

    private fun expensesTopic() {
        sectionTitle("Expenses", 200f)
        val t = data.totals
        if (t.expensesCents <= 0L) { note("No expenses were recorded in this period."); return }
        val cats = t.expenseByCategory.filter { it.value > 0L }.entries.sortedByDescending { it.value }
        donut(cats.map { Slice(it.key, it.value, formatKsh(it.value)) }, "KSh " + compact(t.expensesCents), "${t.expenseCount} expenses")
        val series = dayPoints { it.expensesCents }
        if (series.count { it.second > 0L } > 1) {
            subTitle("Expenses by day")
            chartForDays(series, scope.dailyChart == CHART_LINE) { compact(it) }
        }
        note("Total ${formatKsh(t.expensesCents)} across ${t.expenseCount} entries.", ink, 9f)
    }

    private fun billsTopic() {
        sectionTitle("Bill by bill", 120f)
        if (data.bills.isEmpty()) { note("No bills in this period."); return }
        val cols = if (showCosts) listOf(Col("Time", 0.9f), Col("Reference", 2.2f), Col("Cashier", 2f), Col("Paid by", 1.2f), Col("Items", 0.8f, true), Col("Total", 1.5f, true), Col("Profit", 1.4f, true), Col("Status", 1.2f))
        else listOf(Col("Time", 0.9f), Col("Reference", 2.4f), Col("Cashier", 2.2f), Col("Paid by", 1.3f), Col("Items", 0.8f, true), Col("Total", 1.6f, true), Col("Status", 1.3f))
        beginTable(cols)
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
        data.bills.groupBy { it.dateKey }.toSortedMap().forEach { (date, bills) ->
            val live = bills.filter { it.status != "VOIDED" }
            val total = live.sumOf { it.totalAmountCents - it.returnedCents }
            dayBand(LocalDate.parse(date).format(dayLabel), "${bills.size} bills  ·  ${formatKsh(total)}")
            bills.forEachIndexed { i, b ->
                val time = Instant.ofEpochMilli(b.dispensedAtMillis).atZone(ZoneId.systemDefault()).format(timeFmt)
                val status = when (b.status) { "VOIDED" -> "Voided"; "PARTIALLY_RETURNED" -> "Part returned"; else -> "" }
                val row = mutableListOf(time, b.referenceNumber, b.createdBy.substringBefore('@'), PaymentMethod.label(b.paymentMethod), b.lineCount.toString(), formatKsh(b.totalAmountCents))
                if (showCosts) row += formatKsh(b.grossProfitCents)
                row += status
                tableRow(cols, row, i % 2 == 1)
            }
        }
        endTable()
    }

    /** Draws the whole report and returns the PDF file. */
    fun build(): File {
        startPage()
        Topic.values().forEach { t ->
            if (!scope.has(t)) return@forEach
            if (t.needsCosts && !showCosts) return@forEach
            if (t.needsExpenses && !canExpenses) return@forEach
            when (t) {
                Topic.SUMMARY -> summaryTopic()
                Topic.DAILY_SALES -> dailyTopic()
                Topic.PROFIT -> profitTopic()
                Topic.PAYMENTS -> paymentsTopic()
                Topic.TOP_SELLERS -> topTopic()
                Topic.EXPENSES -> expensesTopic()
                Topic.BILLS -> billsTopic()
            }
            y += 8f
        }
        finishPage()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val oldReport = Regex(".* report \\d{4}-\\d{2}-\\d{2} to \\d{4}-\\d{2}-\\d{2}\\.pdf")
        dir.listFiles()?.forEach { if (oldReport.matches(it.name)) it.delete() }
        val facility = head.name.ifBlank { "SamilliMed" }.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "SamilliMed" }
        val file = File(dir, "$facility report ${data.period.fromKey} to ${data.period.toKey}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }
}
