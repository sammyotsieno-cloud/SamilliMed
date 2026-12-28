package org.samillimed.app.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.ui.home.HomeData
import org.samillimed.app.ui.auth.ChangePasswordDialog
import org.samillimed.app.ui.auth.ProfileDialog
import org.samillimed.app.ui.auth.LockIcon
import org.samillimed.app.ui.navigation.LogOutIcon
import org.samillimed.app.ui.navigation.Route
import org.samillimed.app.ui.navigation.allowed
import org.samillimed.app.ui.navigation.icon
import org.samillimed.app.ui.notebook.HandText
import org.samillimed.app.ui.notebook.MonoLabel
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.theme.NotebookMono
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.desk
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.ink
import org.samillimed.app.ui.theme.page
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.stampRed
import org.samillimed.app.ui.walkin.RoomIllustration
import org.samillimed.app.ui.walkin.Walkin

/**
 * A room's page: its picture at the top, then a line for everything the room holds. Only what
 * the signed-in person may open is listed. The front door also holds Sign out.
 */
@Composable
fun RoomPage(
    room: Route,
    homeData: HomeData,
    onOpen: (Route) -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SamilliTheme.colors
    val accent = c.hand
    val items = roomFunctions(room).filter { it.allowed() }
    val alerts = homeData.alerts
    val low = alerts?.lowProducts ?: 0
    val notices = alerts?.total ?: 0
    val bills = homeData.today.billCount

    val status = when (room) {
        Route.Dispensary -> when {
            !homeData.salesLoaded -> "Opening the counter"
            bills == 0L -> "Counter open, no bills yet today"
            bills == 1L -> "Counter open, 1 bill today"
            else -> "Counter open, $bills bills today"
        }
        Route.Store -> when {
            alerts == null -> "Checking the shelves"
            low == 0 -> "Shelves are stocked"
            low == 1 -> "1 shelf is low"
            else -> "$low shelves are low"
        }
        Route.CashOffice -> "Cash, bills and costs"
        Route.Office -> "Reports, exports and who can do what"
        else -> when {
            alerts == null -> "Checking notices"
            notices == 0 -> "No notices pinned"
            notices == 1 -> "1 notice pinned"
            else -> "$notices notices pinned"
        }
    }
    val scene = when (room) {
        Route.Store -> "store"
        Route.CashOffice -> "cash"
        Route.Office -> "office"
        Route.Door -> "door"
        else -> "dispensary"
    }

    fun tag(route: Route): String? = when (route) {
        Route.Inventory -> if (low > 0) "$low LOW" else null
        Route.Sales -> if (homeData.salesLoaded && bills > 0L) "$bills BILLS" else null
        Route.Alerts -> if (notices > 0) "$notices" else null
        Route.Reports -> null
        else -> null
    }

    Column(modifier.fillMaxSize().background(c.page)) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 6.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Back to the contents", role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text("‹", style = TextStyle(color = accent, fontSize = 34.sp, fontWeight = FontWeight.Bold))
            }
            Column(Modifier.weight(1f)) {
                HandText(room.title, size = 36, color = accent)
                MonoLabel("Page ${room.pageNumber()}  ·  $status")
            }
        }

        BoxWithConstraints(Modifier.weight(1f)) {
            val columns = if (maxWidth >= 520.dp) 2 else 1
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoomIllustration(room = scene, storeLow = low > 0, notices = notices)

                items.chunked(columns).forEach { chunk ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        chunk.forEach { r ->
                            FunctionLine(
                                icon = r.icon(),
                                title = r.title,
                                detail = r.plainLine(),
                                tag = tag(r),
                                accent = accent,
                                modifier = Modifier.weight(1f),
                            ) { onOpen(r) }
                        }
                        repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                if (room == Route.Door) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FunctionLine(
                            icon = LogOutIcon,
                            title = "Sign out",
                            detail = "Leave the shop. You sign in again to come back",
                            tag = null,
                            accent = c.stampRed,
                            modifier = Modifier.weight(1f),
                            onClick = onSignOut,
                        )
                        repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
                    }
                    var showProfile by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FunctionLine(
                            icon = LockIcon,
                            title = "My profile",
                            detail = "Your name, phone and job title",
                            tag = null,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { showProfile = true },
                        )
                        repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
                    }
                    if (showProfile) ProfileDialog(onDismiss = { showProfile = false })
                    var showChangePassword by remember { mutableStateOf(false) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FunctionLine(
                            icon = LockIcon,
                            title = "Change password",
                            detail = "Choose a new password for your sign-in",
                            tag = null,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                            onClick = { showChangePassword = true },
                        )
                        repeat(columns - 1) { Spacer(Modifier.weight(1f)) }
                    }
                    if (showChangePassword) ChangePasswordDialog(onDismiss = { showChangePassword = false })
                }

                if (items.isEmpty() && room != Route.Door) {
                    NoteText("Nothing here is open to your account yet.", color = c.pencil)
                }
            }
        }
    }
}

@Composable
private fun FunctionLine(
    icon: ImageVector,
    title: String,
    detail: String,
    tag: String?,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .heightIn(min = 68.dp)
            .clip(shape)
            .background(c.desk, shape)
            .border(1.dp, c.pageEdge, shape)
            .clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(42.dp).background(accent.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = accent)
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TextStyle(
                    fontFamily = NotebookSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = c.ink,
                ),
            )
            NoteText(detail, size = 12.5f, color = c.pencil)
        }
        if (tag != null) {
            Text(
                tag,
                style = TextStyle(
                    fontFamily = NotebookMono,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    color = accent,
                ),
            )
        }
        Text("›", style = TextStyle(color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold))
    }
}
