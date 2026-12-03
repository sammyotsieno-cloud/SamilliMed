package org.samillimed.app.ui.notebook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.ui.theme.NotebookHand
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.marginLine
import org.samillimed.app.ui.theme.paperRule

/** Handwriting heading. Use for titles only. */
@Composable
fun HandText(text: String, modifier: Modifier = Modifier, size: Int = 30, color: Color = SamilliTheme.colors.hand) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = NotebookHand,
            fontWeight = FontWeight.Bold,
            fontSize = size.sp,
            lineHeight = (size + 4).sp,
            color = color,
        ),
    )
}

/** Sentence text in the serif face. */
@Composable
fun NoteText(
    text: String,
    modifier: Modifier = Modifier,
    size: Float = 15f,
    weight: FontWeight = FontWeight.Normal,
    color: Color = SamilliTheme.colors.textPrimary,
    lineHeight: Float = size * 1.45f,
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = NotebookSerif,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = lineHeight.sp,
            color = color,
        ),
    )
}

/** Small uppercase mono label. */
@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier, color: Color = SamilliTheme.colors.textSecondary, size: Float = 10.5f) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = TextStyle(
            fontFamily = NotebookMono,
            fontWeight = FontWeight.Medium,
            fontSize = size.sp,
            letterSpacing = 1.sp,
            color = color,
        ),
    )
}

/** A rubber stamp: uppercase mono text in a box, tilted. Always words, never colour alone. */
@Composable
fun Stamp(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier
            .rotate(-3f)
            .border(BorderStroke(2.dp, color), RoundedCornerShape(5.dp))
            .padding(horizontal = 9.dp, vertical = 2.dp),
        style = TextStyle(
            fontFamily = NotebookMono,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.5.sp,
            color = color,
        ),
    )
}

/** Plain paper card. */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(c.card, shape)
            .border(1.dp, c.cardBorder, shape)
            .padding(padding),
        content = content,
    )
}

/**
 * Ledger page: ruled lines, a red margin line, text starts to the right of the margin.
 * Lines are drawn every [lineHeight] sp so sentences set at that line height sit on the rules.
 */
@Composable
fun LedgerPage(
    modifier: Modifier = Modifier,
    lineHeight: Float = 28f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val rule = c.paperRule
    val margin = c.marginLine
    Column(
        modifier
            .fillMaxWidth()
            .background(c.card, shape)
            .border(1.dp, c.cardBorder, shape)
            .drawBehind {
                val step = lineHeight.sp.toPx()
                var y = step
                while (y < size.height) {
                    drawLine(rule, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
                val x = 32.dp.toPx()
                drawLine(margin, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
            .padding(start = 46.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        content = content,
    )
}

/** Seven small bars on graph paper. The dashed line marks yesterday's total. The last bar is today. */
@Composable
fun WeekChart(values: List<Long>, yesterday: Long, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val grid = c.paperRule
    val bar = c.hand
    val soft = c.hand.copy(alpha = 0.35f)
    val dash = c.textSecondary
    Canvas(modifier.fillMaxWidth().height(96.dp)) {
        val w = size.width
        val h = size.height
        val maxV = (values.maxOrNull() ?: 0L).coerceAtLeast(yesterday).coerceAtLeast(1L).toFloat()
        // graph paper
        val cell = 16.dp.toPx()
        var gx = 0f
        while (gx <= w) {
            drawLine(grid, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            gx += cell
        }
        var gy = h
        while (gy >= 0f) {
            drawLine(grid, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            gy -= cell
        }
        if (values.isEmpty()) return@Canvas
        val slot = w / values.size
        val barW = slot * 0.5f
        values.forEachIndexed { i, v ->
            val bh = (v / maxV) * (h - 6.dp.toPx())
            val left = i * slot + (slot - barW) / 2f
            drawRect(
                color = if (i == values.lastIndex) bar else soft,
                topLeft = Offset(left, h - bh),
                size = Size(barW, bh.coerceAtLeast(2.dp.toPx())),
            )
        }
        if (yesterday > 0L) {
            val y = h - (yesterday / maxV) * (h - 6.dp.toPx())
            drawLine(
                color = dash,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
        }
    }
}

/** A thin dashed divider between receipt-style lines. */
@Composable
fun DashedRule(modifier: Modifier = Modifier) {
    val color = SamilliTheme.colors.paperRule
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = color,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                )
            },
    )
}
