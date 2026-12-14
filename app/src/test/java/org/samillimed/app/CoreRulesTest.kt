package org.samillimed.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.samillimed.app.data.catalog.Ingredient
import org.samillimed.app.data.catalog.Product
import org.samillimed.app.data.catalog.ProductUnit
import org.samillimed.app.data.catalog.parseKshToCents
import org.samillimed.app.data.catalog.rankedForSearch
import org.samillimed.app.data.inventory.StockBatch
import org.samillimed.app.data.inventory.StockStatus
import org.samillimed.app.data.inventory.batchValueCents
import org.samillimed.app.data.inventory.daysUntilExpiry
import org.samillimed.app.data.inventory.formatMixedUnits
import org.samillimed.app.data.inventory.isExpired
import org.samillimed.app.data.inventory.stockStatus
import org.samillimed.app.data.inventory.suggestedReorderBase
import org.samillimed.app.data.inventory.visitReference
import org.samillimed.app.data.inventory.visitShortLabel
import org.samillimed.app.data.reports.DailySummary
import org.samillimed.app.data.reports.PeriodKind
import org.samillimed.app.data.reports.changePercent
import org.samillimed.app.data.reports.dailySeries
import org.samillimed.app.data.reports.parseDay
import org.samillimed.app.data.reports.periodFor
import org.samillimed.app.data.reports.previous
import org.samillimed.app.data.stockcheck.baseFromParts
import org.samillimed.app.data.stockcheck.partsFromBase
import org.samillimed.app.data.stockcheck.planCorrection
import java.time.LocalDate
import java.time.ZoneId

private fun ms(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private val units = listOf(ProductUnit("Tablet", 1), ProductUnit("Strip", 10), ProductUnit("Box", 100))
private val dot = "\u00b7"

class CoreRulesTest {

    // ---- quantities shown the way people count them ----
    @Test fun mixedUnits_splitsIntoBoxesStripsAndTablets() =
        assertEquals("12 Box $dot 4 Strip $dot 7 Tablet", formatMixedUnits(1247, units))

    @Test fun mixedUnits_zeroShowsSmallestUnit() = assertEquals("0 Tablet", formatMixedUnits(0, units))
    @Test fun mixedUnits_exactBox() = assertEquals("1 Box", formatMixedUnits(100, units))
    @Test fun mixedUnits_exactStrip() = assertEquals("1 Strip", formatMixedUnits(10, units))
    @Test fun mixedUnits_singleUnit() = assertEquals("5 Bottle", formatMixedUnits(5, listOf(ProductUnit("Bottle", 1))))

    // ---- amounts typed by people ----
    @Test fun amount_plainNumber() = assertEquals(125000L, parseKshToCents("1250"))
    @Test fun amount_withCommasAndCents() = assertEquals(125050L, parseKshToCents("1,250.50"))
    @Test fun amount_oneDecimal() = assertEquals(1250L, parseKshToCents("12.5"))
    @Test fun amount_blankIsZero() = assertEquals(0L, parseKshToCents(""))
    @Test fun amount_negativeRefused() = assertNull(parseKshToCents("-5"))
    @Test fun amount_threeDecimalsRefused() = assertNull(parseKshToCents("12.345"))
    @Test fun amount_wordsRefused() = assertNull(parseKshToCents("abc"))

    // ---- expiry ----
    private val today = LocalDate.of(2026, 11, 10)

    @Test fun expiry_yesterdayIsExpired() {
        val e = ms(today.minusDays(1))
        assertEquals(-1L, daysUntilExpiry(e, today))
        assertTrue(isExpired(e, today))
    }

    @Test fun expiry_lastValidDayIsNotExpired() {
        val e = ms(today)
        assertEquals(0L, daysUntilExpiry(e, today))
        assertFalse(isExpired(e, today))
    }

    @Test fun expiry_noDateNeverExpires() = assertFalse(isExpired(null, today))

    // ---- how a product's stock stands ----
    @Test fun status_expiredStockComesFirst() =
        assertEquals(StockStatus.EXPIRED_STOCK, stockStatus(50, true, 10, null, today = today))

    @Test fun status_noStockIsOut() = assertEquals(StockStatus.OUT, stockStatus(0, false, 0, null, today = today))

    @Test fun status_belowReorderLevelIsLow() =
        assertEquals(StockStatus.LOW, stockStatus(5, false, 10, null, today = today))

    @Test fun status_noReorderLevelNeverLow() =
        assertEquals(StockStatus.OK, stockStatus(1, false, 0, null, today = today))

    @Test fun status_expiringWithin90Days() =
        assertEquals(StockStatus.EXPIRING_SOON, stockStatus(50, false, 10, ms(today.plusDays(30)), today = today))

    @Test fun status_farExpiryIsOk() =
        assertEquals(StockStatus.OK, stockStatus(50, false, 10, ms(today.plusDays(200)), today = today))

    // ---- what to order ----
    @Test fun reorder_topsUpToTheDaysOfCover() = assertEquals(90L, suggestedReorderBase(300, 30, 50, 14, 0))
    @Test fun reorder_enoughStockOrdersNothing() = assertEquals(0L, suggestedReorderBase(300, 30, 500, 14, 0))
    @Test fun reorder_noSalesUsesTheReorderLevel() = assertEquals(15L, suggestedReorderBase(0, 30, 5, 14, 20))

    // ---- the cost of stock on the shelf ----
    @Test fun batchValue_isCostPerPackTimesPacksLeft() {
        val b = StockBatch(remainingQuantity = 50, baseUnitsPerReceivingUnit = 10, purchaseCostPerReceivingUnitCents = 20000)
        assertEquals(100000L, batchValueCents(b))
    }

    @Test fun batchValue_emptyBatchIsZero() =
        assertEquals(0L, batchValueCents(StockBatch(remainingQuantity = 0, baseUnitsPerReceivingUnit = 10, purchaseCostPerReceivingUnitCents = 20000)))

    // ---- visit numbers ----
    @Test fun visit_shortLabel() = assertEquals("G-014", visitShortLabel("G", 14))
    @Test fun visit_shortLabelWithoutCode() = assertEquals("G-003", visitShortLabel("", 3))
    @Test fun visit_fullReference() = assertEquals("20261104-G-014", visitReference("2026-11-04", "G", 14))

    // ---- stock check ----
    @Test fun parts_splitLargestFirst() =
        assertEquals(listOf(12L, 4L, 7L), partsFromBase(1247, units).map { it.second })

    @Test fun parts_roundTrip() = assertEquals(1247L, baseFromParts(partsFromBase(1247, units)))

    @Test fun correction_shortageComesOffTheEarliestExpiryFirst() {
        val a = StockBatch(id = "A", remainingQuantity = 30, receivedQuantity = 100, expiryDateMillis = ms(today.plusDays(30)))
        val b = StockBatch(id = "B", remainingQuantity = 50, receivedQuantity = 100, expiryDateMillis = ms(today.plusDays(300)))
        val plan = planCorrection(-40, listOf(b, a))
        assertEquals(listOf("A" to -30L, "B" to -10L), plan.ops.map { it.batchId to it.delta })
        assertEquals(0L, plan.leftover)
    }

    @Test fun correction_shortageBiggerThanStockLeavesTheRest() {
        val a = StockBatch(id = "A", remainingQuantity = 30, receivedQuantity = 100)
        val b = StockBatch(id = "B", remainingQuantity = 50, receivedQuantity = 100)
        assertEquals(20L, planCorrection(-100, listOf(a, b)).leftover)
    }

    @Test fun correction_extraOnlyFitsWhereThereIsRoom() {
        val later = StockBatch(id = "A", remainingQuantity = 90, receivedQuantity = 100, expiryDateMillis = ms(today.plusDays(300)))
        val sooner = StockBatch(id = "B", remainingQuantity = 100, receivedQuantity = 100, expiryDateMillis = ms(today.plusDays(30)))
        val plan = planCorrection(25, listOf(sooner, later))
        assertEquals(listOf("A" to 10L), plan.ops.map { it.batchId to it.delta })
        assertEquals(15L, plan.leftover)
    }

    @Test fun correction_noDifferenceChangesNothing() {
        val plan = planCorrection(0, listOf(StockBatch(id = "A", remainingQuantity = 5, receivedQuantity = 10)))
        assertTrue(plan.ops.isEmpty())
    }

    // ---- report periods ----
    private val wednesday = LocalDate.of(2026, 11, 18)

    @Test fun period_todayComparesWithYesterday() {
        val p = periodFor(PeriodKind.TODAY, wednesday, null, null)
        assertEquals(wednesday.minusDays(1), p.previous().from)
    }

    @Test fun period_weekStartsOnMondayAndComparesWithLastWeek() {
        val p = periodFor(PeriodKind.WEEK, wednesday, null, null)
        assertEquals(LocalDate.of(2026, 11, 16), p.from)
        assertEquals(3, p.days)
        assertEquals(LocalDate.of(2026, 11, 9), p.previous().from)
        assertEquals(LocalDate.of(2026, 11, 11), p.previous().to)
    }

    @Test fun period_monthSoFarComparesWithTheSameDaysLastMonth() {
        val p = periodFor(PeriodKind.MONTH, wednesday, null, null)
        assertEquals("2026-11", p.monthKey(wednesday))
        assertEquals(LocalDate.of(2026, 10, 1), p.previous().from)
        assertEquals(LocalDate.of(2026, 10, 18), p.previous().to)
    }

    @Test fun period_lastMonthIsTheWholeMonth() {
        val p = periodFor(PeriodKind.LAST_MONTH, wednesday, null, null)
        assertEquals(LocalDate.of(2026, 10, 31), p.to)
        assertEquals(LocalDate.of(2026, 9, 30), p.previous().to)
    }

    @Test fun period_customComparesWithTheDaysBefore() {
        val p = periodFor(PeriodKind.CUSTOM, wednesday, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 14))
        assertEquals(LocalDate.of(2026, 11, 5), p.previous().from)
        assertEquals(LocalDate.of(2026, 11, 9), p.previous().to)
        assertNull(p.monthKey(wednesday))
    }

    @Test fun dates_typedInDifferentWays() {
        val expected = LocalDate.of(2026, 11, 1)
        assertEquals(expected, parseDay("01/11/2026"))
        assertEquals(expected, parseDay("1-11-26"))
        assertEquals(expected, parseDay("01112026"))
    }

    @Test fun dates_impossibleOnesRefused() {
        assertNull(parseDay("31/02/2026"))
        assertNull(parseDay("hello"))
    }

    @Test fun change_percentUpAndDown() {
        assertEquals(20.0, changePercent(120, 100)!!, 0.001)
        assertEquals(-50.0, changePercent(50, 100)!!, 0.001)
    }

    @Test fun change_nothingToCompareWith() = assertNull(changePercent(100, 0))

    @Test fun series_daysWithoutSalesShowZero() {
        val s = listOf(DailySummary(dateKey = "2026-11-02", totalSalesCents = 500))
        val series = dailySeries(s, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 3))
        assertEquals(listOf(0L, 500L, 0L), series.map { it.second })
    }

    // ---- search ----
    @Test fun search_singleDrugsComeBeforeCombinations() {
        val single = Product(id = "1", name = "Amoxicillin 500 mg capsules", ingredients = listOf(Ingredient("Amoxicillin", "500 mg")))
        val combo = Product(
            id = "2",
            name = "Amoxicillin + Clavulanic acid",
            ingredients = listOf(Ingredient("Amoxicillin", "500 mg"), Ingredient("Clavulanic acid", "125 mg")),
        )
        val other = Product(id = "3", name = "Amoxicillin syrup bottle")
        assertEquals(listOf("1", "2", "3"), rankedForSearch(listOf(combo, other, single), "amox").map { it.id })
    }
}
