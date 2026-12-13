package org.samillimed.app.ui.notebook

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.ui.theme.NotebookHand
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.ink
import org.samillimed.app.ui.theme.marginLine
import org.samillimed.app.ui.theme.page
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.paperRule
import org.samillimed.app.ui.theme.pencil
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import java.util.Locale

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
    color: Color = SamilliTheme.colors.ink,
    lineHeight: Float = size * 1.45f,
    align: TextAlign = TextAlign.Start,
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
            textAlign = align,
        ),
    )
}

/** Small uppercase mono label. */
@Composable
fun MonoLabel(text: String, modifier: Modifier = Modifier, color: Color = SamilliTheme.colors.pencil, size: Float = 10.5f) {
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

/** A sheet of paper with a thin edge underneath, so it sits on the desk instead of floating. */
fun Modifier.paperSurface(fill: Color, edge: Color): Modifier {
    val shape = RoundedCornerShape(16.dp)
    return this
        .drawBehind {
            drawRoundRect(
                color = edge,
                topLeft = Offset(0f, 3.dp.toPx()),
                size = size,
                cornerRadius = CornerRadius(16.dp.toPx()),
            )
        }
        .background(fill, shape)
        .border(1.dp, edge, shape)
}

/** Plain paper card. */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = SamilliTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .paperSurface(c.page, c.pageEdge)
            .padding(padding),
        content = content,
    )
}

/**
 * Ledger page: a paper card with a red margin line down the left. Put [RuledText] inside it for
 * the lines; everything else on the page stays plain, so rules never run through figures.
 */
@Composable
fun LedgerPage(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = SamilliTheme.colors
    val margin = c.marginLine
    Column(
        modifier
            .fillMaxWidth()
            .paperSurface(c.page, c.pageEdge)
            .drawBehind {
                val x = 32.dp.toPx()
                drawLine(margin, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
            .padding(start = 46.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        content = content,
    )
}

/** Sentences written on ruled lines. The rules are drawn under each line of this text only. */
@Composable
fun RuledText(text: String, modifier: Modifier = Modifier, fontSizeSp: Float = 16f, lineHeightSp: Float = 30f) {
    val c = SamilliTheme.colors
    val rule = c.paperRule
    Text(
        text = text,
        modifier = modifier.drawBehind {
            val step = lineHeightSp.sp.toPx()
            var y = step * 0.86f
            while (y <= size.height + 2f) {
                drawLine(rule, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += step
            }
        },
        style = TextStyle(
            fontFamily = NotebookSerif,
            fontWeight = FontWeight.Normal,
            fontSize = fontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            color = c.ink,
        ),
    )
}

/** Seven days on graph paper, with day letters. The last bar is today; the dashed line is yesterday. */
@Composable
fun WeekChart(values: List<Long>, yesterday: Long, endDate: LocalDate, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val grid = c.paperRule.copy(alpha = 0.7f)
    val bar = c.hand
    val soft = c.hand.copy(alpha = 0.4f)
    val dash = c.pencil
    val allZero = values.all { it <= 0L }
    Column(
        modifier
            .fillMaxWidth()
            .background(c.pageEdge.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(92.dp)) {
            Canvas(Modifier.fillMaxWidth().height(92.dp)) {
                val w = size.width
                val h = size.height
                val cell = 15.dp.toPx()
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
                val maxV = (values.maxOrNull() ?: 0L).coerceAtLeast(yesterday).coerceAtLeast(1L).toFloat()
                val slot = w / values.size
                val barW = slot * 0.5f
                values.forEachIndexed { i, v ->
                    if (v > 0L) {
                        val bh = (v / maxV) * (h - 6.dp.toPx())
                        drawRect(
                            color = if (i == values.lastIndex) bar else soft,
                            topLeft = Offset(i * slot + (slot - barW) / 2f, h - bh),
                            size = Size(barW, bh.coerceAtLeast(2.dp.toPx())),
                        )
                    }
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
            if (allZero) {
                Text(
                    text = "NO SALES RECORDED YET",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(c.page, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    style = TextStyle(
                        fontFamily = NotebookMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp,
                        letterSpacing = 1.sp,
                        color = c.pencil,
                    ),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            for (i in values.indices) {
                val d = endDate.minusDays((values.size - 1 - i).toLong())
                val letter = d.dayOfWeek.getDisplayName(DayStyle.NARROW, Locale.ENGLISH)
                Text(
                    text = letter,
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        fontFamily = NotebookMono,
                        fontWeight = if (i == values.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                        color = if (i == values.lastIndex) c.hand else c.pencil,
                    ),
                )
            }
        }
    }
}

/** A row of small notches filled left to right, like the markings on a measuring cup. */
@Composable
fun Notches(filled: Int, total: Int, color: Color, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp)) {
        for (i in 0 until total) {
            Box(
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .background(if (i < filled) color else c.pageEdge.copy(alpha = 0.6f), RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** A thin dashed divider between receipt-style lines. */
@Composable
fun DashedRule(modifier: Modifier = Modifier) {
    val color = SamilliTheme.colors.pageEdge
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
