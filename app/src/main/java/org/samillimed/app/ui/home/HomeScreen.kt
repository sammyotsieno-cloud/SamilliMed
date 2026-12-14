package org.samillimed.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.Permission
import org.samillimed.app.data.facility.Permissions
import org.samillimed.app.ui.icons.SamilliIcons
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
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.stampRed
import org.samillimed.app.ui.walkin.FloorPlan
import org.samillimed.app.ui.walkin.Walkin
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Home: the pharmacy as a floor plan. Tap a room to walk into it.
 *
 * onMenuClick:    the menu button was tapped.
 * onTabSelected:  shortcuts: 1 Dispense, 2 Receive Stock, 3 Register (managers).
 * onOpenAlerts:   the bell or the front door were tapped.
 * onOpenSales:    the Sales shortcut was tapped.
 * onOpenReports:  the office was tapped.
 * onOpenInventory: the store room was tapped.
 * onOpenTill:     the cash office was tapped.
 */
@Composable
fun HomeScreen(
    data: HomeData,
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {},
    onTabSelected: (Int) -> Unit = {},
    onOpenAlerts: () -> Unit = {},
    onOpenSales: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenInventory: () -> Unit = {},
    onOpenTill: () -> Unit = {},
    isAdmin: Boolean = true,
) {
    val c = SamilliTheme.colors
    val alerts = data.alerts
    val bills = data.today.billCount
    val canReports = Permissions.can(Permission.VIEW_REPORTS)
    val manager = Permissions.can(Permission.RECEIVE_STOCK) && Permissions.can(Permission.REGISTER_ITEMS)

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
        !canReports -> "Managers only"
        isAdmin && data.salesLoaded -> "KSh " + fmtNumber(data.today.profitCents / 100L) + " profit today"
        else -> "Reports and settings"
    }
    val total = alerts?.total ?: 0
    val doorStatus = when {
        alerts == null -> "Checking notices"
        total == 0 -> "No notices"
        total == 1 -> "1 notice pinned"
        else -> "$total notices pinned"
    }

    Column(modifier.fillMaxSize().background(c.desk)) {
        FloorHeader(notificationCount = total, onBellClick = onOpenAlerts, onMenuClick = onMenuClick)

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FloorPlan(
                storeStatus = storeStatus,
                storeLow = low > 0,
                dispensaryStatus = dispensaryStatus,
                cashStatus = "Count the drawer",
                officeStatus = officeStatus,
                officeEnabled = canReports,
                doorStatus = doorStatus,
                notices = total,
                onStore = onOpenInventory,
                onDispensary = { onTabSelected(1) },
                onCash = onOpenTill,
                onOffice = { if (canReports) onOpenReports() },
                onDoor = onOpenAlerts,
            )

            MonoLabel("Shortcuts")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (manager) {
                    Shortcut("Receive stock", Modifier.weight(1f)) { onTabSelected(2) }
                    Shortcut("Register items", Modifier.weight(1f)) { onTabSelected(3) }
                } else {
                    Shortcut("Inventory", Modifier.weight(1f)) { onTabSelected(2) }
                    Shortcut("Sales", Modifier.weight(1f)) { onOpenSales() }
                }
            }

            NoteText(
                text = "Tap a room to walk in. A gap on the shelf means stock really is low, and notes on the door are real notices.",
                size = 13f,
                color = c.pencil,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Shortcut(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    val accent = if (c.isDark) Color(0xFF8FD1A8) else Walkin.forest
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
private fun FloorHeader(notificationCount: Int, onBellClick: () -> Unit, onMenuClick: () -> Unit) {
    val c = SamilliTheme.colors
    val accent = if (c.isDark) Color(0xFF8FD1A8) else Walkin.forest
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
        Column {
            HandText(hello, size = 36, color = accent)
            MonoLabel(date)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBellClick),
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
                    .clickable(onClick = onMenuClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SamilliIcons.Menu, contentDescription = "Menu", modifier = Modifier.size(24.dp), tint = accent)
            }
        }
    }
    DashedRule(Modifier.padding(horizontal = 16.dp))
}
