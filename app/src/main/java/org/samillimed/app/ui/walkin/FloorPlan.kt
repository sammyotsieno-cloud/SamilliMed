package org.samillimed.app.ui.walkin

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.ui.notebook.HandText
import org.samillimed.app.ui.theme.NotebookMono
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/** Colours of the pharmacy rooms. Fixed on purpose: the rooms look the same on every phone. */
object Walkin {
    val wall = Color(0xFFF7EAD2)
    val wallEdge = Color(0xFFB8A27A)
    val plaque = Color(0xFFFFFCF2)
    val plaqueEdge = Color(0xFFD9CFB3)
    val wood = Color(0xFF8A5A30)
    val woodDark = Color(0xFF6E4623)
    val floor = Color(0xFFEBD9B8)
    val forest = Color(0xFF0D4F37)
    val terracotta = Color(0xFFC65D3B)
    val amber = Color(0xFFE4AE42)
    val sage = Color(0xFF7FA39A)
    val ink = Color(0xFF2A2118)
    val pencil = Color(0xFF6B5E4A)
    val night = Color(0x2E1F2A66)
    val lamp = Color(0xFFF8D36A)

    /** Evening and night: lamps on and a blue-ish tint over the rooms. */
    fun isNight(): Boolean {
        val h = LocalTime.now().hour
        return h >= 18 || h < 6
    }
}

// ---- drawing helpers: coordinates are in a small "design" grid, scaled to the card ------------

private fun DrawScope.rc(s: Float, x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 0f) {
    drawRoundRect(c, Offset(x * s, y * s), Size(w * s, h * s), CornerRadius(r * s, r * s))
}

private fun DrawScope.glow(s: Float, cx: Float, cy: Float, r: Float, amount: Float) {
    if (amount <= 0f) return
    val centre = Offset(cx * s, cy * s)
    drawCircle(
        brush = Brush.radialGradient(
            0f to Walkin.lamp.copy(alpha = 0.75f),
            0.45f to Walkin.lamp.copy(alpha = 0.26f),
            1f to Walkin.lamp.copy(alpha = 0f),
            center = centre,
            radius = r * s,
        ),
        radius = r * s,
        center = centre,
        alpha = amount.coerceIn(0f, 1f),
    )
}

/**
 * A scene drawn on a design grid of vbW x vbH, scaled to fill the card and centred. At night the
 * picture gets a blue tint and then the lamps are drawn on top, so lit areas glow.
 */
@Composable
private fun Scene(
    vbW: Float,
    vbH: Float,
    height: Dp,
    night: Boolean,
    lights: (DrawScope.(Float) -> Unit)? = null,
    draw: DrawScope.(Float) -> Unit,
) {
    Canvas(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        val s = maxOf(size.width / vbW, size.height / vbH)
        val ox = (size.width - vbW * s) / 2f
        val oy = (size.height - vbH * s) / 2f
        translate(ox, oy) {
            draw(s)
            if (night) {
                drawRect(Walkin.night, Offset.Zero, Size(vbW * s, vbH * s))
                lights?.invoke(this, s)
            }
        }
    }
}

private data class Item(val x: Float, val y: Float, val w: Float, val h: Float, val c: Color, val r: Float = 0f)

private fun DrawScope.items(s: Float, list: List<Item>) = list.forEach { rc(s, it.x, it.y, it.w, it.h, it.c, it.r) }

// ---- the five rooms ----------------------------------------------------------------------------

@Composable
private fun StoreScene(low: Boolean, night: Boolean) {
    val f = Walkin.forest
    val t = Walkin.terracotta
    val a = Walkin.amber
    val g = Walkin.sage
    Scene(176f, 128f, 128.dp, night) { s ->
        rc(s, 0f, 0f, 176f, 128f, Color(0xFFF1E1C4))
        rc(s, 0f, 122f, 176f, 6f, Color(0xFFD9C7A0))
        rc(s, 6f, 40f, 164f, 5f, Walkin.wood)
        rc(s, 6f, 80f, 164f, 5f, Walkin.wood)
        rc(s, 6f, 120f, 164f, 5f, Walkin.wood)
        items(
            s,
            listOf(
                Item(12f, 20f, 20f, 20f, f), Item(34f, 14f, 18f, 26f, t), Item(54f, 22f, 22f, 18f, a),
                Item(78f, 16f, 16f, 24f, g), Item(96f, 20f, 24f, 20f, f), Item(122f, 12f, 20f, 28f, t),
                Item(144f, 22f, 20f, 18f, a),
                Item(12f, 58f, 22f, 22f, g), Item(36f, 62f, 18f, 18f, f),
                Item(104f, 60f, 20f, 20f, t), Item(126f, 66f, 16f, 14f, a),
                Item(14f, 98f, 12f, 22f, g, 4f), Item(30f, 100f, 12f, 20f, f, 4f), Item(46f, 96f, 12f, 24f, t, 4f),
                Item(62f, 100f, 12f, 20f, a, 4f), Item(78f, 98f, 12f, 22f, g, 4f),
                Item(118f, 100f, 44f, 20f, Color(0xFFC9A66B)), Item(118f, 108f, 44f, 3f, Walkin.wood),
            ),
        )
        if (low) {
            // A gap on the middle shelf and a tag, because something really is low.
            rotate(-4f, Offset(78f * s, 72f * s)) {
                rc(s, 60f, 64f, 36f, 14f, Color(0xFFFBEFD0), 2f)
                drawCircle(Walkin.amber, 3f * s, Offset(68f * s, 71f * s))
                rc(s, 74f, 69f, 16f, 4f, Color(0xFFD6BF86))
            }
        } else {
            items(s, listOf(Item(58f, 60f, 20f, 20f, a), Item(80f, 64f, 18f, 16f, f)))
        }
    }
}

@Composable
private fun OfficeScene(lamp: State<Float>, night: Boolean) {
    Scene(
        136f, 128f, 128.dp, night,
        lights = { s -> glow(s, 106f, 74f, 40f, lamp.value) },
    ) { s ->
        rc(s, 0f, 0f, 136f, 128f, Color(0xFFEADDC2))
        rc(s, 0f, 118f, 136f, 10f, Color(0xFFD9C7A0))
        rc(s, 10f, 12f, 44f, 38f, Walkin.plaque, 2f)
        items(
            s,
            listOf(
                Item(16f, 34f, 6f, 10f, Walkin.forest), Item(25f, 26f, 6f, 18f, Walkin.forest),
                Item(34f, 30f, 6f, 14f, Walkin.forest), Item(43f, 22f, 6f, 22f, Walkin.amber),
                Item(84f, 14f, 40f, 64f, Walkin.wallEdge),
                Item(88f, 20f, 32f, 16f, Color(0xFFC9B88F)), Item(88f, 42f, 32f, 16f, Color(0xFFC9B88F)),
                Item(88f, 64f, 32f, 10f, Color(0xFFC9B88F)),
                Item(24f, 104f, 90f, 12f, Color(0xFFB7503A), 3f),
                Item(10f, 84f, 116f, 10f, Walkin.wood, 2f), Item(16f, 94f, 6f, 28f, Walkin.woodDark),
                Item(114f, 94f, 6f, 28f, Walkin.woodDark),
                Item(26f, 64f, 34f, 20f, Walkin.ink, 2f), Item(29f, 67f, 28f, 14f, Walkin.sage),
                Item(68f, 76f, 26f, 8f, Walkin.plaque),
            ),
        )
        rc(s, 104f, 70f, 3f, 14f, Walkin.ink)
        val shade = Path().apply {
            moveTo(96f * s, 70f * s); lineTo(114f * s, 70f * s); lineTo(108f * s, 60f * s); lineTo(102f * s, 60f * s); close()
        }
        drawPath(shade, Walkin.forest)
    }
}

@Composable
private fun DispensaryScene(lamp: State<Float>, bob: State<Float>, night: Boolean) {
    val f = Walkin.forest
    val t = Walkin.terracotta
    val a = Walkin.amber
    val g = Walkin.sage
    Scene(
        322f, 148f, 150.dp, night,
        lights = { s ->
            glow(s, 251f, 30f, 62f, lamp.value)
            glow(s, 251f, 98f, 40f, lamp.value * 0.7f)
        },
    ) { s ->
        rc(s, 0f, 0f, 322f, 148f, Color(0xFFF4E4C6))
        rc(s, 0f, 108f, 322f, 40f, Color(0xFF9CC5B5))
        rc(s, 10f, 30f, 302f, 5f, Walkin.wood)
        rc(s, 10f, 62f, 302f, 5f, Walkin.wood)
        items(
            s,
            listOf(
                Item(14f, 12f, 20f, 18f, f), Item(36f, 8f, 16f, 22f, t), Item(54f, 14f, 22f, 16f, a), Item(78f, 10f, 18f, 20f, g),
                Item(98f, 12f, 24f, 18f, f), Item(124f, 6f, 16f, 24f, t), Item(142f, 14f, 22f, 16f, a), Item(166f, 10f, 18f, 20f, g),
                Item(186f, 12f, 24f, 18f, f), Item(212f, 8f, 16f, 22f, t), Item(230f, 14f, 22f, 16f, a), Item(254f, 10f, 18f, 20f, g),
                Item(274f, 12f, 30f, 18f, f),
                Item(14f, 44f, 14f, 18f, t, 4f), Item(30f, 46f, 14f, 16f, g, 4f), Item(46f, 42f, 14f, 20f, f, 4f),
                Item(62f, 46f, 14f, 16f, a, 4f), Item(78f, 44f, 14f, 18f, t, 4f), Item(94f, 46f, 14f, 16f, g, 4f),
                Item(112f, 42f, 24f, 20f, f), Item(138f, 46f, 20f, 16f, a), Item(160f, 44f, 24f, 18f, t),
                Item(188f, 42f, 22f, 20f, g), Item(212f, 46f, 24f, 16f, f), Item(238f, 44f, 22f, 18f, a),
                Item(262f, 42f, 40f, 20f, t),
            ),
        )
        // The pharmacist behind the counter, breathing very slowly.
        translate(0f, bob.value * s) {
            drawCircle(Color(0xFFE8B896), 9f * s, Offset(160f * s, 76f * s))
            val coat = Path().apply {
                moveTo(144f * s, 112f * s)
                quadraticBezierTo(146f * s, 86f * s, 160f * s, 86f * s)
                quadraticBezierTo(174f * s, 86f * s, 176f * s, 112f * s)
                close()
            }
            drawPath(coat, Color.White)
            rc(s, 156f, 90f, 8f, 14f, Walkin.forest)
        }
        rc(s, 0f, 104f, 322f, 14f, Walkin.wood)
        rc(s, 0f, 118f, 322f, 30f, Walkin.woodDark)
        items(
            s,
            listOf(
                Item(40f, 94f, 52f, 10f, Walkin.plaque), Item(232f, 86f, 40f, 18f, Color(0xFFC9D0CB), 3f),
                Item(238f, 80f, 28f, 8f, Walkin.plaque),
            ),
        )
        // A pendant lamp hangs over the counter.
        rc(s, 250f, 0f, 2f, 16f, Walkin.ink)
        val shade = Path().apply {
            moveTo(240f * s, 24f * s); lineTo(262f * s, 24f * s); lineTo(256f * s, 14f * s); lineTo(246f * s, 14f * s); close()
        }
        drawPath(shade, Walkin.forest)
    }
}

@Composable
private fun CashScene(clock: State<LocalTime>, night: Boolean) {
    Scene(176f, 108f, 108.dp, night) { s ->
        rc(s, 0f, 0f, 176f, 108f, Color(0xFFEADDC2))
        rc(s, 0f, 70f, 176f, 38f, Walkin.wood)
        items(
            s,
            listOf(
                Item(20f, 38f, 64f, 40f, Walkin.ink, 4f), Item(26f, 43f, 52f, 16f, Walkin.sage),
                Item(26f, 63f, 12f, 8f, Walkin.pencil), Item(41f, 63f, 12f, 8f, Walkin.pencil),
                Item(56f, 63f, 12f, 8f, Walkin.pencil), Item(70f, 63f, 8f, 8f, Walkin.forest),
                Item(14f, 76f, 76f, 12f, Color(0xFFC9D0CB), 2f),
                Item(104f, 32f, 26f, 40f, Walkin.plaque),
                Item(108f, 40f, 18f, 2f, Walkin.wallEdge), Item(108f, 46f, 14f, 2f, Walkin.wallEdge),
                Item(108f, 52f, 18f, 2f, Walkin.wallEdge),
                Item(138f, 56f, 28f, 22f, Walkin.terracotta, 3f), Item(138f, 56f, 28f, 6f, Color(0xFFA8442A)),
            ),
        )
        // A wall clock that shows the real time.
        val cx = 150f * s
        val cy = 22f * s
        drawCircle(Walkin.plaque, 12f * s, Offset(cx, cy))
        drawCircle(Walkin.wood, 12f * s, Offset(cx, cy), style = Stroke(width = 2f * s))
        val now = clock.value
        val minute = now.minute + now.second / 60f
        val hour = (now.hour % 12) + minute / 60f
        val hAngle = Math.toRadians((hour * 30f).toDouble())
        val mAngle = Math.toRadians((minute * 6f).toDouble())
        drawLine(
            Walkin.ink, Offset(cx, cy),
            Offset(cx + (6f * s * sin(hAngle)).toFloat(), cy - (6f * s * cos(hAngle)).toFloat()),
            strokeWidth = 2f * s,
        )
        drawLine(
            Walkin.ink, Offset(cx, cy),
            Offset(cx + (9f * s * sin(mAngle)).toFloat(), cy - (9f * s * cos(mAngle)).toFloat()),
            strokeWidth = 1.2f * s,
        )
    }
}

@Composable
private fun DoorScene(notices: Int, night: Boolean) {
    Scene(
        136f, 108f, 108.dp, night,
        lights = { s -> glow(s, 99f, 40f, 34f, 0.8f) },
    ) { s ->
        rc(s, 0f, 0f, 136f, 108f, Color(0xFFEADDC2))
        rc(s, 8f, 12f, 52f, 56f, Walkin.wood)
        rc(s, 11f, 15f, 46f, 50f, Color(0xFFC9A66B))
        // One pinned note per real notice, up to three.
        if (notices >= 1) rotate(-5f, Offset(22f * s, 28f * s)) { rc(s, 14f, 20f, 18f, 16f, Color(0xFFFBEFD0)) }
        if (notices >= 2) rotate(4f, Offset(44f * s, 30f * s)) { rc(s, 36f, 22f, 18f, 16f, Color(0xFFF6DCD8)) }
        if (notices >= 3) rc(s, 16f, 44f, 20f, 16f, Walkin.plaque)
        if (notices >= 1) drawCircle(Color(0xFFA8322A), 2f * s, Offset(23f * s, 20f * s))
        if (notices >= 2) drawCircle(Color(0xFFA8322A), 2f * s, Offset(45f * s, 22f * s))
        rc(s, 76f, 10f, 46f, 84f, Walkin.wood)
        rc(s, 80f, 14f, 38f, 76f, Walkin.sage)
        rc(s, 82f, 18f, 34f, 46f, Color(0xFFCFE5D6))
        rc(s, 87f, 70f, 24f, 12f, Walkin.plaque, 3f)
        rc(s, 70f, 94f, 58f, 10f, Walkin.terracotta, 2f)
    }
}

// ---- corridors and the entrance ------------------------------------------------------------------

/** A strip of floor between two rows of rooms, with a footpath and a staff member walking along it. */
@Composable
private fun Corridor(progress: State<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(26.dp)) {
        val midY = size.height / 2f
        val pad = 6.dp.toPx()
        drawLine(
            color = Walkin.wallEdge.copy(alpha = 0.8f),
            start = Offset(pad, midY),
            end = Offset(size.width - pad, midY),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)),
        )
        val x = 18.dp.toPx() + progress.value * (size.width - 36.dp.toPx())
        // seen from above: shadow, white shoulders, head
        drawOval(Color(0x22000000), Offset(x - 8.dp.toPx(), midY - 3.dp.toPx()), Size(16.dp.toPx(), 12.dp.toPx()))
        drawRoundRect(
            Color.White, Offset(x - 8.dp.toPx(), midY - 7.dp.toPx()), Size(16.dp.toPx(), 10.dp.toPx()),
            CornerRadius(5.dp.toPx(), 5.dp.toPx()),
        )
        drawCircle(Color(0xFFE8B896), 4.5.dp.toPx(), Offset(x, midY - 2.dp.toPx()))
    }
}

/** The bottom wall of the pharmacy with a doorway and a mat. */
@Composable
private fun Entrance(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val w = size.width
            val gapHalf = 34.dp.toPx()
            val top = 4.dp.toPx()
            val thick = 8.dp.toPx()
            drawRoundRect(Walkin.wood, Offset(0f, top), Size(w / 2f - gapHalf, thick), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
            drawRoundRect(Walkin.wood, Offset(w / 2f + gapHalf, top), Size(w / 2f - gapHalf, thick), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
            drawRoundRect(
                Walkin.terracotta, Offset(w / 2f - 26.dp.toPx(), top + thick + 3.dp.toPx()), Size(52.dp.toPx(), 12.dp.toPx()),
                CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )
        }
        Text(
            text = "ENTRANCE",
            modifier = Modifier.padding(top = 22.dp),
            style = TextStyle(
                fontFamily = NotebookMono,
                fontWeight = FontWeight.Medium,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
                color = Walkin.pencil,
            ),
        )
    }
}

// ---- a room card: scene on top, a hand-lettered plaque below -------------------------------------

@Composable
private fun Room(
    name: String,
    status: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    scene: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .shadow(4.dp, shape)
            .clip(shape)
            .background(Walkin.wall)
            .border(2.dp, Walkin.wallEdge, shape)
            .alpha(if (enabled) 1f else 0.6f)
            .clickable(enabled = enabled, onClickLabel = "Walk into $name", role = Role.Button, onClick = onClick),
    ) {
        scene()
        Row(
            Modifier
                .fillMaxWidth()
                .background(Walkin.plaque)
                .border(1.dp, Walkin.plaqueEdge)
                .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)
                .height(46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                HandText(name, size = 22, color = Walkin.forest)
                Text(
                    text = status.uppercase(),
                    maxLines = 2,
                    style = TextStyle(
                        fontFamily = NotebookMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.5.sp,
                        lineHeight = 11.sp,
                        color = Walkin.pencil,
                    ),
                )
            }
            Box(
                Modifier.size(26.dp).background(Walkin.forest, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("›", style = TextStyle(color = Walkin.wall, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

/**
 * The pharmacy as a floor plan. Each room is a tappable little scene; what it shows comes from
 * the app's real data. A gap on the shelf appears only when stock is low, and notes are pinned on
 * the door only for real notices. The walking figure and the lamps are scenery.
 */
@Composable
fun FloorPlan(
    storeStatus: String,
    storeLow: Boolean,
    dispensaryStatus: String,
    cashStatus: String,
    officeStatus: String,
    officeEnabled: Boolean,
    doorStatus: String,
    notices: Int,
    onStore: () -> Unit,
    onDispensary: () -> Unit,
    onCash: () -> Unit,
    onOffice: () -> Unit,
    onDoor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val night = remember { Walkin.isNight() }
    val context = LocalContext.current
    // People who turned animations off in Android settings get still rooms.
    val still = remember {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) {
            false
        }
    }
    val infinite = rememberInfiniteTransition(label = "rooms")
    val lamp: State<Float> = if (still) {
        rememberUpdatedState(1f)
    } else {
        infinite.animateFloat(
            initialValue = 0.82f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
            label = "lamp",
        )
    }
    val bob: State<Float> = if (still) {
        rememberUpdatedState(0f)
    } else {
        infinite.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "bob",
        )
    }
    val walkA: State<Float> = if (still) {
        rememberUpdatedState(0.3f)
    } else {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Reverse),
            label = "walkA",
        )
    }
    val walkB: State<Float> = if (still) {
        rememberUpdatedState(0.7f)
    } else {
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(21000, easing = LinearEasing), RepeatMode.Reverse),
            label = "walkB",
        )
    }
    val clock = produceState(LocalTime.now()) {
        while (true) {
            delay(20_000L)
            value = LocalTime.now()
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .background(Walkin.woodDark, RoundedCornerShape(20.dp))
            .padding(bottom = 4.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Walkin.wood, RoundedCornerShape(20.dp))
                .padding(8.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Walkin.floor, RoundedCornerShape(12.dp))
                    .drawBehind {
                        // floor tiles
                        val step = 28.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            drawLine(Walkin.wallEdge.copy(alpha = 0.22f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(Walkin.wallEdge.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                            y += step
                        }
                    }
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Room("Store room", storeStatus, Modifier.weight(1.3f), onClick = onStore) { StoreScene(storeLow, night) }
                    Room("Office", officeStatus, Modifier.weight(1f), enabled = officeEnabled, onClick = onOffice) {
                        OfficeScene(lamp, night)
                    }
                }
                Corridor(walkA)
                Room("Dispensary", dispensaryStatus, Modifier.fillMaxWidth(), onClick = onDispensary) {
                    DispensaryScene(lamp, bob, night)
                }
                Corridor(walkB)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Room("Cash office", cashStatus, Modifier.weight(1.3f), onClick = onCash) { CashScene(clock, night) }
                    Room("Front door", doorStatus, Modifier.weight(1f), onClick = onDoor) { DoorScene(notices, night) }
                }
                Entrance()
            }
        }
    }
}

/**
 * One room's picture, for the top of that room's page. room is one of
 * "dispensary", "store", "cash", "office", "door". Same scenes as the floor plan, without
 * the walking figure; the lamps stay lit.
 */
@Composable
fun RoomIllustration(room: String, storeLow: Boolean, notices: Int, modifier: Modifier = Modifier) {
    val night = remember { Walkin.isNight() }
    val lamp = rememberUpdatedState(1f)
    val bob = rememberUpdatedState(0f)
    val clock = produceState(LocalTime.now()) {
        while (true) {
            delay(20_000L)
            value = LocalTime.now()
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Walkin.wall)
            .border(2.dp, Walkin.wallEdge, shape),
    ) {
        when (room) {
            "store" -> StoreScene(storeLow, night)
            "office" -> OfficeScene(lamp, night)
            "cash" -> CashScene(clock, night)
            "door" -> DoorScene(notices, night)
            else -> DispensaryScene(lamp, bob, night)
        }
    }
}
