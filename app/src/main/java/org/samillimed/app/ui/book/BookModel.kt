package org.samillimed.app.ui.book

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.parseHexColor
import org.samillimed.app.ui.navigation.Route
import org.samillimed.app.ui.navigation.allowed
import org.samillimed.app.ui.walkin.Walkin

/*
 * The book's map: which functions live in which room. Every screen of the app is listed here, so
 * nothing is left out when the side menu goes away. A room page shows only what the signed-in
 * person is allowed to open.
 */

/** The five rooms, in page order. */
val BookRooms: List<Route> = listOf(
    Route.Dispensary,
    Route.Store,
    Route.CashOffice,
    Route.Office,
    Route.Door,
)

/** The screens inside a room. */
fun roomFunctions(room: Route): List<Route> = when (room) {
    Route.Dispensary -> listOf(Route.Dispense, Route.DrugIndex)
    Route.Store -> listOf(
        Route.Inventory,
        Route.ReceiveStock,
        Route.StockCheck,
        Route.RegisteredProducts,
        Route.RegisteredServices,
        Route.Register,
    )
    Route.CashOffice -> listOf(Route.Till, Route.Sales, Route.Expenses)
    Route.Office -> listOf(Route.Reports, Route.Export, Route.StaffAccess, Route.Branding)
    Route.Door -> listOf(Route.Alerts)
    else -> emptyList()
}

/** The room a screen belongs to, so that its tab lights up. Null for Home and Settings. */
fun roomOf(route: Route): Route? = when {
    route in BookRooms -> route
    else -> BookRooms.firstOrNull { route in roomFunctions(it) }
}

/** A room shows in the book when the person may open at least one thing in it. The door is always there. */
fun roomVisible(room: Route): Boolean = room == Route.Door || roomFunctions(room).any { it.allowed() }

fun Route.pageNumber(): Int = when (this) {
    Route.Dispensary -> 2
    Route.Store -> 3
    Route.CashOffice -> 4
    Route.Office -> 5
    Route.Door -> 6
    else -> 1
}

/** One plain line saying what a screen is for. Shown on the room pages and nowhere else. */
fun Route.plainLine(): String = when (this) {
    Route.Dispense -> "Sell medicines, services and lab tests"
    Route.DrugIndex -> "Classes, uses, doses and cautions at a glance"
    Route.Inventory -> "What is on the shelves, and what to reorder"
    Route.ReceiveStock -> "Book in a supplier delivery"
    Route.StockCheck -> "Count the shelves and compare"
    Route.RegisteredProducts -> "The medicines and items you sell"
    Route.RegisteredServices -> "The services and lab tests you offer"
    Route.Register -> "Add a new item, service or lab test"
    Route.Till -> "Count the cash in the drawer"
    Route.Sales -> "Today's bills, receipts and returns"
    Route.Expenses -> "Rent, salaries, transport and more"
    Route.Reports -> "Sales, profit, top sellers and payments"
    Route.Export -> "Save sheets to the phone"
    Route.StaffAccess -> "Add accounts and choose what staff can see and do"
    Route.Branding -> "Your name, logo and colours"
    Route.Alerts -> "Expired, low and expiring stock"
    Route.Settings -> "Appearance, font and text size"
    else -> ""
}

/** The label on a room's tab. Short, because tabs are narrow. */
fun Route.tabLabel(): String = when (this) {
    Route.Home -> "Contents"
    Route.Dispensary -> "Dispense"
    Route.Store -> "Store"
    Route.CashOffice -> "Cash"
    Route.Office -> "Office"
    Route.Door -> "Door"
    Route.Settings -> "Settings"
    else -> title
}

fun roomColor(route: Route): Color = when (route) {
    Route.Home -> Color(0xFFA8322A)
    Route.Dispensary -> Walkin.forest
    Route.Store -> Walkin.terracotta
    Route.CashOffice -> Color(0xFF4E7C8C)
    Route.Office -> Color(0xFFB8862B)
    Route.Door -> Walkin.woodDark
    else -> Walkin.pencil
}

/** People who turned animations off in Android settings get a book that opens without moving. */
internal fun animationsOff(context: Context): Boolean = try {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (e: Exception) {
    false
}

/** Who is signed in, shown at the foot of the contents page. Set by the book around every screen. */
val LocalSignedInAs = compositionLocalOf<String?> { null }

/**
 * The colour of the book's cloth: the cover, the spiral binding and the screen headers. It is the
 * facility's own main colour when one is set, so the book looks like the facility's book.
 */
@Composable
fun bookCloth(): Color {
    val dark = SamilliTheme.colors.isDark
    val brand = parseHexColor(Brand.primaryHex)
    return if (brand != null) {
        lerp(brand, Color.Black, if (dark) 0.6f else 0.42f)
    } else {
        if (dark) Color(0xFF14291F) else Color(0xFF1F4A36)
    }
}
