package org.samillimed.app.data.reports.pdf

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.inventory.DispensingRecord
import org.samillimed.app.data.reports.DailySummary
import org.samillimed.app.data.reports.Period
import org.samillimed.app.data.reports.ProductStat
import org.samillimed.app.data.reports.ReportTotals
import org.samillimed.app.data.reports.combinedByProduct
import org.samillimed.app.data.reports.previous
import org.samillimed.app.data.reports.toDailySummary
import org.samillimed.app.data.reports.totals
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Everything a report draws from, read once. */
class ReportData(
    val period: Period,
    val previous: Period?,
    val summaries: List<DailySummary>,
    val previousSummaries: List<DailySummary>,
    val totals: ReportTotals,
    val previousTotals: ReportTotals?,
    val stats: List<ProductStat>,
    val bills: List<DispensingRecord>,
)

private suspend fun <T> Task<T>.awaitIt(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
}

/** Reads only what the chosen topics need. Needs an internet connection for a complete answer. */
suspend fun loadReportData(period: Period, scope: ReportScope): ReportData {
    val db = FacilityScope.firestore()
    val today = LocalDate.now()

    suspend fun summaries(p: Period): List<DailySummary> =
        db.collection(FacilityScope.path("dailySummaries"))
            .whereGreaterThanOrEqualTo("dateKey", p.fromKey)
            .whereLessThanOrEqualTo("dateKey", p.toKey)
            .get().awaitIt().documents.map { it.toDailySummary() }

    val current = summaries(period)
    val prev: Period? = if (scope.compare) period.previous() else null
    val prevSummaries = if (prev != null) summaries(prev) else emptyList()

    val stats: List<ProductStat> = if (scope.has(Topic.TOP_SELLERS) || scope.has(Topic.SUMMARY)) {
        val monthKey = period.monthKey(today)
        val query = if (monthKey != null) {
            db.collection(FacilityScope.path("productMonthStats")).whereEqualTo("monthKey", monthKey)
        } else {
            db.collection(FacilityScope.path("productDayStats"))
                .whereGreaterThanOrEqualTo("dateKey", period.fromKey)
                .whereLessThanOrEqualTo("dateKey", period.toKey)
        }
        query.get().awaitIt().documents.mapNotNull { it.toObject(ProductStat::class.java) }.combinedByProduct()
    } else {
        emptyList()
    }

    val bills: List<DispensingRecord> = if (scope.has(Topic.BILLS)) {
        db.collection(FacilityScope.path("dispensingRecords"))
            .whereGreaterThanOrEqualTo("dateKey", period.fromKey)
            .whereLessThanOrEqualTo("dateKey", period.toKey)
            .get().awaitIt().documents.mapNotNull { it.toObject(DispensingRecord::class.java) }
            .sortedBy { it.dispensedAtMillis }
    } else {
        emptyList()
    }

    return ReportData(
        period = period,
        previous = prev,
        summaries = current,
        previousSummaries = prevSummaries,
        totals = current.totals(),
        previousTotals = if (prev != null) prevSummaries.totals() else null,
        stats = stats,
        bills = bills,
    )
}
