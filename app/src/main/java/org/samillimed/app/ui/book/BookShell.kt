package org.samillimed.app.ui.book

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.samillimed.app.ui.home.HomeData
import org.samillimed.app.ui.home.HomeScreen
import org.samillimed.app.ui.icons.SamilliIcons
import org.samillimed.app.ui.navigation.Route
import org.samillimed.app.ui.navigation.icon
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.desk
import org.samillimed.app.ui.theme.page
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.tagEdge
import org.samillimed.app.ui.theme.tagPaper

private val SpiralWidth = 20.dp
private val StripWidth = 58.dp
private val BarHeight = 56.dp

/**
 * The book around every signed-in screen.
 *
 * Held upright, a page fills the screen: the spiral runs down the left edge and the index tabs sit
 * along the bottom. On a wide screen (a phone turned sideways, a tablet, an unfolded phone) the
 * book opens flat: the contents are the left page, the page you are on is the right page, the
 * spiral runs down the middle and the tabs stand on the right edge. Nothing is left blank.
 *
 * current:   the screen being shown.
 * onNavigate: opens a screen from inside a room (back returns to the room).
 * onJump:    the tabs: go to a room or the contents (back returns to the contents).
 */
@Composable
fun BookShell(
    current: Route,
    homeData: HomeData,
    onNavigate: (Route) -> Unit,
    onJump: (Route) -> Unit,
    userEmail: String?,
    onSignOut: () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = SamilliTheme.colors
    CompositionLocalProvider(LocalSignedInAs provides userEmail) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(c.desk)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val spread = maxWidth >= 640.dp

        if (spread) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().background(c.page)) {
                    HomeScreen(
                        data = homeData,
                        onOpen = onJump,
                        onOpenSettings = { onJump(Route.Settings) },
                    )
                }
                Spiral(Modifier.fillMaxHeight().width(SpiralWidth + 4.dp))
                Box(Modifier.weight(1.25f).fillMaxHeight().background(c.page)) {
                    if (current == Route.Home) {
                        TodayPage(data = homeData, onOpen = onNavigate)
                    } else {
                        content()
                    }
                }
                TabStrip(current = current, onJump = onJump)
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                Spiral(Modifier.fillMaxHeight().width(SpiralWidth))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .consumeWindowInsets(WindowInsets.navigationBars),
                    ) {
                        content()
                    }
                    TabBar(current = current, onJump = onJump)
                }
            }
        }

        val hint = when {
            current == Route.Home -> "home" to "Tap a room on the plan to walk in."
            current in BookRooms -> "room" to "Tap a line to open it. The tabs jump between rooms."
            else -> null
        }
        if (hint != null) {
            FirstUseHint(
                key = hint.first,
                text = hint.second,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (spread) 14.dp else BarHeight + 22.dp),
            )
        }
    }
    }
}

// ---- the spiral binding ---------------------------------------------------------------------

@Composable
private fun Spiral(modifier: Modifier = Modifier) {
    val dark = SamilliTheme.colors.isDark
    val band = bookCloth()
    val metal = if (dark) Color(0xFFB9C4BD) else Color(0xFFD9DED8)
    val hole = if (dark) Color(0xFF0A120E) else Color(0xFF0F2A1E)
    Canvas(modifier.background(band)) {
        val step = 24.dp.toPx()
        var y = step / 2f
        while (y < size.height) {
            drawCircle(hole, 3.dp.toPx(), Offset(size.width * 0.8f, y))
            drawRoundRect(
                Color.Black.copy(alpha = 0.3f),
                topLeft = Offset(size.width * 0.1f, y - 1.dp.toPx()),
                size = Size(size.width * 0.95f, 5.dp.toPx()),
                cornerRadius = CornerRadius(2.5.dp.toPx()),
            )
            drawRoundRect(
                metal,
                topLeft = Offset(size.width * 0.1f, y - 2.5.dp.toPx()),
                size = Size(size.width * 0.95f, 5.dp.toPx()),
                cornerRadius = CornerRadius(2.5.dp.toPx()),
            )
            y += step
        }
    }
}

// ---- index tabs -----------------------------------------------------------------------------

private fun tabsFor(): List<Route> = buildList {
    add(Route.Home)
    BookRooms.filter { roomVisible(it) }.forEach { add(it) }
    add(Route.Settings)
}

private fun isHere(tab: Route, current: Route): Boolean =
    tab == current || (tab in BookRooms && tab == roomOf(current))

@Composable
private fun TabButton(tab: Route, current: Route, shape: RoundedCornerShape, onJump: (Route) -> Unit, modifier: Modifier) {
    val here = isHere(tab, current)
    val colour = if (tab == Route.Home) SamilliTheme.colors.headerStart else roomColor(tab)
    val label = tab.tabLabel()
    Column(
        modifier
            .clip(shape)
            .background(if (here) colour else colour.copy(alpha = 0.55f))
            .clickable(onClickLabel = "Go to $label", role = Role.Tab) { onJump(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            if (tab == Route.Home) SamilliIcons.Home else tab.icon(),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Color.White,
        )
        Text(
            label.uppercase(),
            maxLines = 1,
            style = TextStyle(
                fontFamily = NotebookMono,
                fontWeight = if (here) FontWeight.Bold else FontWeight.Medium,
                fontSize = 8.sp,
                letterSpacing = 0.3.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** Tabs along the bottom edge, for a page held upright. */
@Composable
private fun TabBar(current: Route, onJump: (Route) -> Unit) {
    val c = SamilliTheme.colors
    val tabs = tabsFor()
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.desk)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 6.dp)
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
        tabs.forEach { tab ->
            TabButton(tab, current, shape, onJump, Modifier.weight(1f).height(BarHeight - 4.dp))
        }
    }
}

/** Tabs standing on the right edge, for the open book. */
@Composable
private fun TabStrip(current: Route, onJump: (Route) -> Unit) {
    val c = SamilliTheme.colors
    val tabs = tabsFor()
    Column(
        Modifier
            .fillMaxHeight()
            .width(StripWidth)
            .background(c.desk)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val shape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)
        tabs.forEach { tab ->
            TabButton(tab, current, shape, onJump, Modifier.fillMaxWidth().height(46.dp))
        }
    }
}

// ---- a note pencilled in the margin, shown once ----------------------------------------------

@Composable
internal fun FirstUseHint(key: String, text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("samillimed_book", Context.MODE_PRIVATE) }
    var visible by remember(key) { mutableStateOf(!prefs.getBoolean(key, false)) }

    fun dismiss() {
        prefs.edit().putBoolean(key, true).apply()
        visible = false
    }

    if (visible) {
        LaunchedEffect(key) {
            delay(8000L)
            dismiss()
        }
        val c = SamilliTheme.colors
        val shape = RoundedCornerShape(6.dp)
        Box(
            modifier
                .padding(horizontal = 24.dp)
                .background(c.tagPaper, shape)
                .border(1.dp, c.tagEdge, shape)
                .clickable(onClickLabel = "Dismiss the note") { dismiss() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            NoteText(text = text, size = 14f, color = c.pencil)
        }
    }
}
