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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import java.time.LocalTime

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
    val night = Color(0x29242C5C)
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
            colors = listOf(Walkin.lamp.copy(alpha = 0.9f), Walkin.lamp.copy(alpha = 0f)),
            center = centre,
            radius = r * s,
        ),
        radius = r * s,
        center = centre,
        alpha = amount.coerceIn(0f, 1f),
    )
}

/** A scene drawn on a design grid of vbW x vbH, scaled to fill the card and centred. */
@Composable
private fun Scene(vbW: Float, vbH: Float, height: Dp, draw: DrawScope.(Float) -> Unit) {
    Canvas(Modifier.fillMaxWidth().height(height).clipToBounds()) {
        val s = maxOf(size.width / vbW, size.height / vbH)
        val ox = (size.width - vbW * s) / 2f
        val oy = (size.height - vbH * s) / 2f
        translate(ox, oy) { draw(s) }
    }
}

private data class Item(val x: Float, val y: Float, val w: Float, val h: Float, val c: Color, val r: Float = 0f)

private fun DrawScope.items(s: Float, list: List<Item>) = list.forEach { rc(s, it.x, it.y, it.w, it.h, it.c, it.r) }

// ---- the five rooms ----------------------------------------------------------------------------

@Composable
private fun StoreScene(low: Boolean) {
    val f = Walkin.forest
    val t = Walkin.terracotta
    val a = Walkin.amber
    val g = Walkin.sage
    Scene(176f, 128f, 112.dp) { s ->
        rc(s, 0f, 0f, 176f, 128f, Color(0xFFF1E1C4))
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
    Scene(136f, 128f, 112.dp) { s ->
        rc(s, 0f, 0f, 136f, 128f, Color(0xFFEADDC2))
        rc(s, 10f, 12f, 44f, 38f, Walkin.plaque, 2f)
        items(
            s,
            listOf(
                Item(16f, 34f, 6f, 10f, Walkin.forest), Item(25f, 26f, 6f, 18f, Walkin.forest),
                Item(34f, 30f, 6f, 14f, Walkin.forest), Item(43f, 22f, 6f, 22f, Walkin.amber),
                Item(84f, 14f, 40f, 64f, Walkin.wallEdge),
                Item(88f, 20f, 32f, 16f, Color(0xFFC9B88F)), Item(88f, 42f, 32f, 16f, Color(0xFFC9B88F)),
                Item(88f, 64f, 32f, 10f, Color(0xFFC9B88F)),
                Item(10f, 84f, 116f, 10f, Walkin.wood, 2f), Item(16f, 94f, 6f, 30f, Walkin.woodDark),
                Item(114f, 94f, 6f, 30f, Walkin.woodDark),
                Item(26f, 64f, 34f, 20f, Walkin.ink, 2f), Item(29f, 67f, 28f, 14f, Walkin.sage),
                Item(68f, 76f, 26f, 8f, Walkin.plaque),
            ),
        )
        glow(s, 106f, 78f, 26f, if (night) lamp.value else 0f)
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
    Scene(322f, 148f, 130.dp) { s ->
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
        glow(s, 300f, 90f, 34f, if (night) lamp.value else 0f)
    }
}

@Composable
private fun CashScene() {
    Scene(176f, 108f, 96.dp) { s ->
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
    }
}

@Composable
private fun DoorScene(notices: Int) {
    Scene(136f, 108f, 96.dp) { s ->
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
 * the app's real data. Nothing here is staged: a gap on the shelf appears only when stock is low,
 * and notes are pinned on the door only for real notices.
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

    Box(
        modifier
            .fillMaxWidth()
            .background(Walkin.woodDark, RoundedCornerShape(20.dp))
            .padding(bottom = 4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Walkin.wood, RoundedCornerShape(20.dp))
                .padding(8.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Walkin.floor, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Room("Store room", storeStatus, Modifier.weight(1.3f), onClick = onStore) { StoreScene(storeLow) }
                    Room("Office", officeStatus, Modifier.weight(1f), enabled = officeEnabled, onClick = onOffice) {
                        OfficeScene(lamp, night)
                    }
                }
                Room("Dispensary", dispensaryStatus, Modifier.fillMaxWidth(), onClick = onDispensary) {
                    DispensaryScene(lamp, bob, night)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Room("Cash office", cashStatus, Modifier.weight(1.3f), onClick = onCash) { CashScene() }
                    Room("Front door", doorStatus, Modifier.weight(1f), onClick = onDoor) { DoorScene(notices) }
                }
            }
            if (night) {
                Box(
                    Modifier
                        .matchParentSize()
                        .padding(0.dp)
                        .background(Walkin.night, RoundedCornerShape(12.dp)),
                )
            }
        }
    }
}
