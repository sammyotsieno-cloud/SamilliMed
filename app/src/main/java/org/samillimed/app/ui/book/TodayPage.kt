package org.samillimed.app.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.facility.Permission
import org.samillimed.app.data.facility.Permissions
import org.samillimed.app.ui.alerts.alertDetail
import org.samillimed.app.ui.alerts.alertIcon
import org.samillimed.app.ui.alerts.alertTag
import org.samillimed.app.ui.home.HomeData
import org.samillimed.app.ui.inventory.fmtNumber
import org.samillimed.app.ui.navigation.Route
import org.samillimed.app.ui.notebook.HandText
import org.samillimed.app.ui.notebook.MonoLabel
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.notebook.WeekChart
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.ink
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.stampAmber
import org.samillimed.app.ui.theme.stampRed
import java.time.format.DateTimeFormatter

/**
 * The right-hand page when the book lies open on Home: today's numbers and what needs attention.
 * Everything here is real data; figures the person may not see are left out, not blanked.
 */
@Composable
fun TodayPage(data: HomeData, onOpen: (Route) -> Unit, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val canSales = Permissions.can(Permission.VIEW_SALES)
    val canCosts = Permissions.can(Permission.VIEW_COSTS)
    val alerts = data.alerts
    val date = data.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            HandText("Today", size = 40)
            MonoLabel(date)
        }

        if (canSales) {
            if (!data.salesLoaded) {
                NoteText("Counting today's bills...", color = c.pencil)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Figure("Bills", data.today.billCount.toString(), Modifier.weight(1f))
                    Figure("Sales", "KSh " + fmtNumber(data.today.totalSalesCents / 100L), Modifier.weight(1.4f))
                    if (canCosts) {
                        Figure("Profit", "KSh " + fmtNumber(data.today.profitCents / 100L), Modifier.weight(1.4f))
                    }
                }
                MonoLabel("The last 7 days")
                WeekChart(
                    values = data.weekSalesCents,
                    yesterday = data.yesterday.totalSalesCents,
                    endDate = data.date,
                )
            }
        }

        MonoLabel("Needs attention")
        when {
            alerts == null -> NoteText("Checking the shelves...", color = c.pencil)
            alerts.items.isEmpty() -> NoteText("Nothing needs attention. The shelves are in order.", color = c.pencil)
            else -> {
                alerts.items.take(6).forEach { a ->
                    val urgent = a.kind == org.samillimed.app.data.inventory.AlertKind.EXPIRED ||
                        a.kind == org.samillimed.app.data.inventory.AlertKind.OUT
                    val tone = if (urgent) c.stampRed else c.stampAmber
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = "See all notices", role = Role.Button) { onOpen(Route.Alerts) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(alertIcon(a), contentDescription = null, modifier = Modifier.size(22.dp), tint = tone)
                        Column(Modifier.weight(1f)) {
                            Text(
                                a.product.name,
                                maxLines = 1,
                                style = TextStyle(
                                    fontFamily = NotebookSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = c.ink,
                                ),
                            )
                            NoteText(alertDetail(a, data.date), size = 12.5f, color = c.pencil)
                        }
                        MonoLabel(alertTag(a, data.date), color = tone)
                    }
                }
                if (alerts.items.size > 6) {
                    NoteText("and ${alerts.items.size - 6} more at the front door", size = 13f, color = c.pencil)
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .background(c.pageEdge.copy(alpha = 0.25f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        MonoLabel(label)
        Text(
            value,
            maxLines = 1,
            style = TextStyle(
                fontFamily = NotebookSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = c.hand,
            ),
        )
    }
}
