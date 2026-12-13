package org.samillimed.app.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * Notebook colours, worked out from the facility's existing theme, so the brand colours still apply.
 * Alert colours (red, amber, green) are fixed on purpose: they must look the same in every facility.
 */

/** Ruled lines and graph paper. */
val SamilliColors.paperRule: Color get() = if (isDark) Color(0xFF2B3B33) else Color(0xFFCFD9E2)

/** The red margin line down the left of a ledger page. */
val SamilliColors.marginLine: Color get() = if (isDark) Color(0xFF7A4540) else Color(0xFFE8A39C)

/** Ink for handwriting headings, selected tabs and the ribbon. Follows the facility's main colour. */
val SamilliColors.hand: Color get() = if (isDark) deltaText else headerStart

val SamilliColors.stampGreen: Color get() = if (isDark) deltaText else headerStart
val SamilliColors.stampAmber: Color get() = if (isDark) Color(0xFFE4AE42) else Color(0xFF8A5A00)
val SamilliColors.stampRed: Color get() = if (isDark) Color(0xFFF08A7E) else Color(0xFFA8322A)

/** Warning amber for bars and pockets. */
val SamilliColors.warn: Color get() = Color(0xFFE4AE42)

/** Manila shelf tag. */
val SamilliColors.tagPaper: Color get() = if (isDark) Color(0xFF3A3220) else Color(0xFFFBEFD0)
val SamilliColors.tagEdge: Color get() = if (isDark) Color(0xFF6B5B2E) else Color(0xFFD6BF86)

/** Foil blister pack. */
val SamilliColors.foilStart: Color get() = if (isDark) Color(0xFF2A3731) else Color(0xFFEEF0EC)
val SamilliColors.foilEnd: Color get() = if (isDark) Color(0xFF1F2B26) else Color(0xFFD7DCD8)
val SamilliColors.foilBed: Color get() = if (isDark) Color(0xFF14201B) else Color(0xFFC9D0CB)
val SamilliColors.pocketBed: Color get() = if (isDark) Color(0xFF22302A) else Color(0xFFF3F5F2)
val SamilliColors.pocketCream: Color get() = Color(0xFFEFE8D2)
val SamilliColors.pocketGreen: Color get() = if (isDark) Color(0xFF5DAE7C) else Color(0xFF2E7D5B)

/*
 * The notebook's own surfaces. Light is a cream desk with cream pages; dark is the night-shift
 * version (deep green desk), not the old purple, so the paper idea survives after dark.
 */
val SamilliColors.desk: Color get() = if (isDark) Color(0xFF0E1814) else Color(0xFFF4EDDA)
val SamilliColors.page: Color get() = if (isDark) Color(0xFF172720) else Color(0xFFFFFCF2)
val SamilliColors.pageEdge: Color get() = if (isDark) Color(0xFF2C4036) else Color(0xFFD9CFB3)
val SamilliColors.ink: Color get() = if (isDark) Color(0xFFE9EFE6) else Color(0xFF1E2B25)
val SamilliColors.pencil: Color get() = if (isDark) Color(0xFF9DB0A3) else Color(0xFF596358)
