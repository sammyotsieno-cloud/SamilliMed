package org.samillimed.app.data.export

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.finance.Expense
import org.samillimed.app.data.inventory.DispensingLine
import org.samillimed.app.data.inventory.DispensingRecord
import org.samillimed.app.data.inventory.DispensingServiceLine
import org.samillimed.app.data.inventory.StockBatch
import org.samillimed.app.data.till.TillCount

private const val BILL_LIMIT = 5000L
private const val LINE_LIMIT = 20000L

class SalesExport(
    val bills: List<DispensingRecord>,
    val lines: List<DispensingLine>,
    val serviceLines: List<DispensingServiceLine>,
    /** True when the limit was reached, so the very oldest rows of the period may be missing. */
    val truncated: Boolean,
)

private fun friendly(error: Exception): String =
    when ((error as? FirebaseFirestoreException)?.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "There is no internet connection. Try again when you are back online."
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "You are not allowed to export this."
        else -> error.message ?: "The data could not be read."
    }

/** One-time reads for exports. Each one reads once and stops, so nothing stays open. */
class ExportRepository {
    private val db get() = FacilityScope.firestore()

    fun loadSales(fromMillis: Long, toMillis: Long, onResult: (SalesExport) -> Unit, onFailure: (String) -> Unit) {
        val d = db
        Tasks.whenAllSuccess<QuerySnapshot>(
            listOf(
                d.collection(FacilityScope.path("dispensingRecords"))
                    .whereGreaterThanOrEqualTo("dispensedAtMillis", fromMillis)
                    .whereLessThan("dispensedAtMillis", toMillis).limit(BILL_LIMIT).get(),
                d.collection(FacilityScope.path("dispensingLines"))
                    .whereGreaterThanOrEqualTo("createdAtMillis", fromMillis)
                    .whereLessThan("createdAtMillis", toMillis).limit(LINE_LIMIT).get(),
                d.collection(FacilityScope.path("dispensingServiceLines"))
                    .whereGreaterThanOrEqualTo("createdAtMillis", fromMillis)
                    .whereLessThan("createdAtMillis", toMillis).limit(LINE_LIMIT).get(),
            ),
        ).addOnSuccessListener { r ->
            onResult(
                SalesExport(
                    bills = r[0].documents.mapNotNull { it.toObject(DispensingRecord::class.java) },
                    lines = r[1].documents.mapNotNull { it.toObject(DispensingLine::class.java) },
                    serviceLines = r[2].documents.mapNotNull { it.toObject(DispensingServiceLine::class.java) },
                    truncated = r[0].size() >= BILL_LIMIT || r[1].size() >= LINE_LIMIT || r[2].size() >= LINE_LIMIT,
                ),
            )
        }.addOnFailureListener { onFailure(friendly(it)) }
    }

    fun loadExpenses(fromKey: String, toKey: String, onResult: (List<Expense>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(FacilityScope.path("expenses"))
            .whereGreaterThanOrEqualTo("dateKey", fromKey)
            .whereLessThanOrEqualTo("dateKey", toKey)
            .limit(5000)
            .get()
            .addOnSuccessListener { s -> onResult(s.documents.mapNotNull { it.toObject(Expense::class.java) }) }
            .addOnFailureListener { onFailure(friendly(it)) }
    }

    fun loadStock(onResult: (List<StockBatch>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(FacilityScope.path("stockBatches"))
            .whereGreaterThan("remainingQuantity", 0)
            .get()
            .addOnSuccessListener { s -> onResult(s.documents.mapNotNull { it.toObject(StockBatch::class.java) }) }
            .addOnFailureListener { onFailure(friendly(it)) }
    }

    fun loadTillCounts(onResult: (List<TillCount>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(FacilityScope.path("tillCounts"))
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(500)
            .get()
            .addOnSuccessListener { s -> onResult(s.documents.mapNotNull { it.toObject(TillCount::class.java) }) }
            .addOnFailureListener { onFailure(friendly(it)) }
    }
}
