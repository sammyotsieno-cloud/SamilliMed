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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.catalog.formatKsh
import org.samillimed.app.data.facility.Permission
import org.samillimed.app.data.facility.Permissions
import org.samillimed.app.ui.alerts.alertDetail
import org.samillimed.app.ui.alerts.alertTag
import org.samillimed.app.ui.alerts.alertUrgent
import org.samillimed.app.ui.icons.SamilliIcons
import org.samillimed.app.ui.inventory.fmtNumber
import org.samillimed.app.ui.notebook.DashedRule
import org.samillimed.app.ui.notebook.HandText
import org.samillimed.app.ui.notebook.LedgerPage
import org.samillimed.app.ui.notebook.MonoLabel
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.notebook.PaperCard
import org.samillimed.app.ui.notebook.Stamp
import org.samillimed.app.ui.notebook.WeekChart
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.stampAmber
import org.samillimed.app.ui.theme.stampGreen
import org.samillimed.app.ui.theme.stampRed
import org.samillimed.app.ui.theme.tagEdge
import org.samillimed.app.ui.theme.tagPaper
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Home screen in the Counter Notebook style, on live data.
 *
 * onMenuClick:    the menu button in the header was tapped.
 * onTabSelected:  a bottom bar tab was tapped (0 Home, 1 Dispense, 2 Receive Stock, 3 Register).
 * onOpenAlerts:   the bell, a shelf tag or "View all" were tapped.
 * onOpenSales:    the ledger page was tapped (today's bills).
 * onOpenReports:  kept for the caller; profit now sits on the ledger page.
 * onOpenInventory: the stock line was tapped.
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
    isAdmin: Boolean = true,
) {
    val c = SamilliTheme.colors
    val alerts = data.alerts
    val today = data.date
    val bills = data.today.billCount

    Column(modifier.fillMaxSize().background(c.background)) {
        NotebookHeader(
            notificationCount = alerts?.total ?: 0,
            onBellClick = onOpenAlerts,
            onMenuClick = onMenuClick,
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- ledger page: what is happening today -------------------------------------
            LedgerPage(Modifier.clickable(onClick = onOpenSales)) {
                MonoLabel("Today", modifier = Modifier.padding(bottom = 4.dp))
                val sentence = ledgerSentence(data, isAdmin)
                NoteText(text = sentence, size = 15.5f, lineHeight = 28f)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Figure("Sales", if (data.salesLoaded) "KSh " + fmtNumber(data.today.totalSalesCents / 100L) else "–", Modifier.weight(1f))
                    Figure("Bills", if (data.salesLoaded) fmtNumber(bills) else "–", Modifier.weight(1f))
                    if (isAdmin) {
                        Figure("Profit", if (data.salesLoaded) "KSh " + fmtNumber(data.today.profitCents / 100L) else "–", Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
                MonoLabel("Last 7 days · dashed line is yesterday")
                Spacer(Modifier.height(4.dp))
                WeekChart(values = data.weekSalesCents, yesterday = data.yesterday.totalSalesCents)
                Spacer(Modifier.height(8.dp))
                NoteText(
                    text = "Today is only part of a day, so compare it with yesterday’s full total.",
                    size = 12.5f,
                    color = c.textSecondary,
                )
            }

            // ---- stock value, admin only ---------------------------------------------------
            if (isAdmin && alerts != null) {
                PaperCard(Modifier.clickable(onClick = onOpenInventory)) {
                    MonoLabel("Stock on the shelves, at cost")
                    Spacer(Modifier.height(4.dp))
                    NoteText(formatKsh(alerts.stockValueCents), size = 22f, weight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    NoteText("Open Inventory to see it product by product.", size = 12.5f, color = c.textSecondary)
                }
            }

            // ---- needs attention: shelf tags -----------------------------------------------
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HandText("Needs attention", size = 28)
                Text(
                    text = "View all",
                    modifier = Modifier
                        .clickable(onClick = onOpenAlerts)
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                    style = TextStyle(
                        fontFamily = NotebookSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = c.hand,
                    ),
                )
            }
            when {
                alerts == null -> PaperCard { NoteText("Checking the shelves…", color = c.textSecondary) }
                alerts.items.isEmpty() -> PaperCard {
                    NoteText("Nothing needs attention.", weight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    NoteText(
                        "Nothing is expired, out of stock, low or close to expiry.",
                        size = 13f,
                        color = c.textSecondary,
                    )
                }
                else -> {
                    alerts.items.take(5).forEach { a ->
                        val urgent = alertUrgent(a, today)
                        ShelfTag(
                            title = a.product.name,
                            detail = alertDetail(a, today),
                            tag = alertTag(a, today),
                            urgent = urgent,
                            onClick = onOpenAlerts,
                        )
                    }
                    if (alerts.items.size > 5) {
                        Text(
                            text = "+ ${alerts.items.size - 5} more",
                            modifier = Modifier
                                .clickable(onClick = onOpenAlerts)
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            style = TextStyle(
                                fontFamily = NotebookMono,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = c.hand,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        NotebookBottomBar(
            isAdmin = Permissions.can(Permission.RECEIVE_STOCK) && Permissions.can(Permission.REGISTER_ITEMS),
            selected = 0,
            onSelect = onTabSelected,
        )
    }
}

/** Two short sentences on the ruled lines: what is happening, then how it compares with yesterday. */
private fun ledgerSentence(data: HomeData, isAdmin: Boolean): String {
    if (!data.salesLoaded) return "Opening today’s page…"
    val bills = data.today.billCount
    if (bills == 0L) return "No bills yet today.\n\nThe first sale will be written here."
    val first = "You have made KSh ${fmtNumber(data.today.totalSalesCents / 100L)} from $bills bill${if (bills == 1L) "" else "s"}."
    val y = data.yesterday.totalSalesCents
    val second = if (y > 0L) {
        "That is ${Math.round(data.today.totalSalesCents * 100.0 / y)}% of yesterday so far."
    } else {
        "There is no sale from yesterday to compare with."
    }
    return "$first\n\n$second"
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    Column(modifier) {
        MonoLabel(label)
        NoteText(value, size = 17f, weight = FontWeight.Bold, color = c.textPrimary, lineHeight = 22f)
    }
}

/** One alert as a manila shelf tag with a stamp. */
@Composable
private fun ShelfTag(title: String, detail: String, tag: String, urgent: Boolean, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val stampColor = if (urgent) c.stampRed else c.stampAmber
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.tagPaper, shape)
            .border(1.dp, c.tagEdge, shape)
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(10.dp)
                .background(c.background, CircleShape)
                .border(1.dp, c.tagEdge, CircleShape),
        )
        Column(Modifier.weight(1f)) {
            NoteText(title, size = 15.5f, weight = FontWeight.SemiBold, lineHeight = 20f)
            NoteText(detail, size = 12.5f, color = c.textSecondary, lineHeight = 17f)
        }
        Stamp(tag, stampColor)
    }
}

@Composable
private fun NotebookHeader(notificationCount: Int, onBellClick: () -> Unit, onMenuClick: () -> Unit) {
    val c = SamilliTheme.colors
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
            HandText(hello, size = 36)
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
                Icon(SamilliIcons.Bell, contentDescription = "Notifications", modifier = Modifier.size(24.dp), tint = c.hand)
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
                                color = c.card,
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
                Icon(SamilliIcons.Menu, contentDescription = "Menu", modifier = Modifier.size(24.dp), tint = c.hand)
            }
        }
    }
    DashedRule(Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun NotebookBottomBar(isAdmin: Boolean, selected: Int, onSelect: (Int) -> Unit) {
    val c = SamilliTheme.colors
    val tabs = if (isAdmin) {
        listOf(
            "Home" to SamilliIcons.Home,
            "Dispense" to SamilliIcons.Pill,
            "Receive Stock" to SamilliIcons.BoxPlus,
            "Registers" to SamilliIcons.ClipboardPlus,
        )
    } else {
        listOf(
            "Home" to SamilliIcons.Home,
            "Dispense" to SamilliIcons.Pill,
            "Inventory" to SamilliIcons.Box,
            "Sales" to SamilliIcons.Coins,
        )
    }
    Column(Modifier.fillMaxWidth().background(c.card)) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(c.cardBorder))
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            tabs.forEachIndexed { i, (label, icon) ->
                val on = i == selected
                val tint = if (on) c.hand else c.textSecondary
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelect(i) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(54.dp)
                            .height(30.dp)
                            .background(if (on) c.hand.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(15.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(23.dp), tint = tint)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = NotebookSerif,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = tint,
                        ),
                    )
                }
            }
        }
    }
}
