package org.samillimed.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.Permission
import org.samillimed.app.data.facility.Permissions
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.ui.book.BookRooms
import org.samillimed.app.ui.book.LocalSignedInAs
import org.samillimed.app.ui.branding.LogoPlate
import org.samillimed.app.ui.book.pageNumber
import org.samillimed.app.ui.book.plainLine
import org.samillimed.app.ui.book.roomFunctions
import org.samillimed.app.ui.book.roomVisible
import org.samillimed.app.ui.icons.MoreIcons
import org.samillimed.app.ui.icons.SamilliIcons
import org.samillimed.app.ui.navigation.Route
import org.samillimed.app.ui.navigation.allowed
import org.samillimed.app.ui.inventory.fmtNumber
import org.samillimed.app.ui.notebook.DashedRule
import org.samillimed.app.ui.notebook.HandText
import org.samillimed.app.ui.notebook.MonoLabel
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.desk
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.ink
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.stampRed
import org.samillimed.app.ui.walkin.FloorPlan
import org.samillimed.app.ui.walkin.Walkin
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Home is the contents page of the book: the pharmacy as a sketched floor plan, with the
 * contents lines under it. Tap a room to walk in.
 *
 * onOpen:         open a screen or a room.
 * onOpenSettings: the pencil-case button.
 */
@Composable
fun HomeScreen(
    data: HomeData,
    modifier: Modifier = Modifier,
    onOpen: (Route) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val c = SamilliTheme.colors
    val alerts = data.alerts
    val bills = data.today.billCount
    val canReports = Permissions.can(Permission.VIEW_REPORTS)
    val canCosts = Permissions.can(Permission.VIEW_COSTS)
    val manager = Permissions.can(Permission.RECEIVE_STOCK) && Permissions.can(Permission.REGISTER_ITEMS)
    val rooms = BookRooms.filter { roomVisible(it) }

    val low = alerts?.lowProducts ?: 0
    val storeStatus = when {
        alerts == null -> "Checking the shelves"
        low == 0 -> "Shelves are stocked"
        low == 1 -> "1 shelf low"
        else -> "$low shelves low"
    }
    val dispensaryStatus = when {
        !data.salesLoaded -> "Opening the counter"
        bills == 0L -> "Counter open · no bills yet"
        bills == 1L -> "Counter open · 1 bill today"
        else -> "Counter open · $bills bills today"
    }
    val officeStatus = when {
        !canReports -> "People and settings"
        canCosts && data.salesLoaded -> "KSh " + fmtNumber(data.today.profitCents / 100L) + " profit today"
        else -> "Reports and settings"
    }
    val total = alerts?.total ?: 0
    val doorStatus = when {
        alerts == null -> "Checking notices"
        total == 0 -> "No notices"
        total == 1 -> "1 notice pinned"
        else -> "$total notices pinned"
    }

    val shortcuts = (if (manager) listOf(Route.ReceiveStock, Route.Register) else listOf(Route.Inventory, Route.Sales))
        .filter { it.allowed() }

    Column(modifier.fillMaxSize().background(c.desk)) {
        FloorHeader(notificationCount = total, onBellClick = { onOpen(Route.Alerts) }, onSettingsClick = onOpenSettings)

        BoxWithConstraints(Modifier.weight(1f)) {
            // On a wide page the plan and the contents lines sit side by side, so nothing is blank.
            val wide = maxWidth >= 600.dp
            val plan: @Composable () -> Unit = {
                FloorPlan(
                    storeStatus = storeStatus,
                    storeLow = low > 0,
                    dispensaryStatus = dispensaryStatus,
                    cashStatus = "Count the drawer",
                    officeStatus = officeStatus,
                    officeEnabled = roomVisible(Route.Office),
                    doorStatus = doorStatus,
                    notices = total,
                    onStore = { onOpen(Route.Store) },
                    onDispensary = { onOpen(Route.Dispensary) },
                    onCash = { onOpen(Route.CashOffice) },
                    onOffice = { if (roomVisible(Route.Office)) onOpen(Route.Office) },
                    onDoor = { onOpen(Route.Door) },
                )
            }
            val lines: @Composable () -> Unit = {
                MonoLabel("Contents")
                rooms.forEach { room ->
                    ContentsLine(
                        title = room.title,
                        detail = roomFunctions(room).filter { it.allowed() }.joinToString(" · ") { it.title },
                        page = room.pageNumber().toString(),
                    ) { onOpen(room) }
                }
                ContentsLine(
                    title = "Settings",
                    detail = Route.Settings.plainLine(),
                    page = "•",
                ) { onOpenSettings() }
                val who = LocalSignedInAs.current
                if (who != null) {
                    Spacer(Modifier.height(10.dp))
                    MonoLabel("Signed in as $who")
                }
                if (Brand.isSet) {
                    MonoLabel("Powered by SamilliMed", color = c.pencil.copy(alpha = 0.7f), size = 9.5f)
                }
                if (shortcuts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MonoLabel("Quick ways in")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        shortcuts.forEach { r ->
                            Shortcut(r.title, Modifier.weight(1f)) { onOpen(r) }
                        }
                    }
                }
            }

            if (wide) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) { plan() }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())
                            .windowInsetsPadding(WindowInsets.navigationBars),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) { lines() }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    plan()
                    Spacer(Modifier.height(8.dp))
                    lines()
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/** One line of the contents: the name, dotted leaders, the page number, and what is inside. */
@Composable
private fun ContentsLine(title: String, detail: String, page: String, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    val leader = c.pencil.copy(alpha = 0.6f)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                title,
                style = TextStyle(
                    fontFamily = NotebookSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = c.ink,
                ),
            )
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .height(8.dp)
                    .drawBehind {
                        drawLine(
                            color = leader,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx())),
                        )
                    },
            )
            MonoLabel(page, color = c.ink)
        }
        if (detail.isNotEmpty()) {
            NoteText(detail, size = 12.5f, color = c.pencil)
        }
    }
}

@Composable
private fun Shortcut(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    val accent = c.hand
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(52.dp)
            .clip(shape)
            .border(1.5.dp, accent, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = NotebookSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = accent,
            ),
        )
    }
}

@Composable
private fun FloorHeader(notificationCount: Int, onBellClick: () -> Unit, onSettingsClick: () -> Unit) {
    val c = SamilliTheme.colors
    val accent = c.hand
    val hello = remember {
        val h = LocalTime.now().hour
        when {
            h < 12 -> "Good morning"
            h < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val date = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")) }
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (Brand.logo != null || Brand.name.isNotBlank()) {
                LogoPlate(size = 46.dp)
                Spacer(Modifier.width(10.dp))
            }
            Column {
                HandText(hello, size = 34, color = accent)
                MonoLabel(if (Brand.name.isNotBlank()) Brand.name + "  ·  " + date else date)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Notices", role = Role.Button, onClick = onBellClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SamilliIcons.Bell, contentDescription = "Notifications", modifier = Modifier.size(24.dp), tint = accent)
                if (notificationCount > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-6).dp, y = 6.dp)
                            .size(18.dp)
                            .background(c.stampRed, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (notificationCount > 9) "9+" else notificationCount.toString(),
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = NotebookMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.sp,
                                color = c.desk,
                            ),
                        )
                    }
                }
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Settings", role = Role.Button, onClick = onSettingsClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MoreIcons.Settings, contentDescription = "Settings", modifier = Modifier.size(24.dp), tint = accent)
            }
        }
    }
    DashedRule(Modifier.padding(horizontal = 16.dp))
}
