package org.samillimed.app.data.reports.pdf

import android.content.Context
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.samillimed.app.data.facility.FacilityScope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val RANK_PROFIT = "PROFIT"
const val RANK_QTY = "QTY"
const val RANK_BOTH = "BOTH"
const val RANK_MARGIN = "MARGIN"

/** The ranking lists chosen, in the order they print. Older saved scopes said BOTH. */
fun ReportScope.ranks(): List<String> {
    val set = rankBy.split(",").map { it.trim() }.flatMap { if (it == RANK_BOTH) listOf(RANK_QTY, RANK_PROFIT) else listOf(it) }.toSet()
    val out = listOf(RANK_QTY, RANK_PROFIT, RANK_MARGIN).filter { it in set }
    return out.ifEmpty { listOf(RANK_QTY) }
}
const val CHART_BAR = "BAR"
const val CHART_PIE = "PIE"
const val CHART_TABLE = "TABLE"
const val CHART_LINE = "LINE"

/** One section of a report. The order here is the order in the PDF. */
enum class Topic(
    val key: String,
    val title: String,
    val detail: String,
    val needsCosts: Boolean = false,
    val needsExpenses: Boolean = false,
) {
    SUMMARY("summary", "At a glance", "Key figures and what stands out"),
    DAILY_SALES("daily", "Sales day by day", "Every day compared, and the busiest weekdays"),
    PROFIT("profit", "Profit day by day", "Profit and margin for each day", needsCosts = true),
    PAYMENTS("payments", "How clients paid", "Cash, M-Pesa, card and other"),
    TOP_SELLERS("top", "Top sellers", "The best products, ranked the way you choose"),
    EXPENSES("expenses", "Expenses", "What the money was spent on, and when", needsExpenses = true),
    BILLS("bills", "Bill by bill", "Every bill, grouped by day"),
}

/** What goes into a report and how it looks. Saved scopes are kept per person. */
data class ReportScope(
    val name: String,
    val topics: List<String>,
    val topN: Int = 10,
    val rankBy: String = "$RANK_QTY,$RANK_PROFIT",
    val topChart: String = CHART_BAR,
    val dailyChart: String = CHART_BAR,
    val landscape: Boolean = false,
    val compare: Boolean = true,
) {
    fun has(t: Topic) = t.key in topics

    /** Takes out what this person may not see. */
    fun allowed(showCosts: Boolean, canExpenses: Boolean): ReportScope =
        copy(topics = topics.filter { key ->
            val t = Topic.values().firstOrNull { it.key == key } ?: return@filter false
            (!t.needsCosts || showCosts) && (!t.needsExpenses || canExpenses)
        })

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("topics", JSONArray(topics)).put("topN", topN).put("rankBy", rankBy)
        .put("topChart", topChart).put("dailyChart", dailyChart).put("landscape", landscape).put("compare", compare)

    companion object {
        fun fromJson(o: JSONObject): ReportScope {
            val arr = o.optJSONArray("topics") ?: JSONArray()
            return ReportScope(
                name = o.optString("name", "Custom"),
                topics = (0 until arr.length()).map { arr.getString(it) },
                topN = o.optInt("topN", 10).coerceIn(3, 50),
                rankBy = o.optString("rankBy", "$RANK_QTY,$RANK_PROFIT"),
                topChart = o.optString("topChart", CHART_BAR),
                dailyChart = o.optString("dailyChart", CHART_BAR),
                landscape = o.optBoolean("landscape", false),
                compare = o.optBoolean("compare", true),
            )
        }
    }
}

object ReportPresets {
    private fun keys(vararg t: Topic) = t.map { it.key }

    val all: List<ReportScope> = listOf(
        ReportScope("Owner overview", keys(Topic.SUMMARY, Topic.DAILY_SALES, Topic.PROFIT, Topic.PAYMENTS, Topic.TOP_SELLERS, Topic.EXPENSES)),
        ReportScope("Sales and products", keys(Topic.SUMMARY, Topic.DAILY_SALES, Topic.TOP_SELLERS, Topic.PAYMENTS), rankBy = RANK_QTY),
        ReportScope("Finance", keys(Topic.SUMMARY, Topic.PROFIT, Topic.EXPENSES, Topic.PAYMENTS)),
        ReportScope("Daily closing", keys(Topic.SUMMARY, Topic.PAYMENTS, Topic.BILLS), compare = false),
        ReportScope("Bill by bill", keys(Topic.BILLS), compare = false, landscape = true),
    )
}

class ReportPrefs(val defaultName: String, val saved: List<ReportScope>) {
    fun copy(defaultName: String = this.defaultName, saved: List<ReportScope> = this.saved) = ReportPrefs(defaultName, saved)

    fun find(name: String): ReportScope? =
        saved.firstOrNull { it.name == name } ?: ReportPresets.all.firstOrNull { it.name == name }

    fun toJson(): String = JSONObject()
        .put("default", defaultName)
        .put("scopes", JSONArray(saved.map { it.toJson() }))
        .toString()

    companion object {
        fun fromJson(text: String?): ReportPrefs {
            if (text.isNullOrBlank()) return ReportPrefs("", emptyList())
            return runCatching {
                val o = JSONObject(text)
                val arr = o.optJSONArray("scopes") ?: JSONArray()
                ReportPrefs(o.optString("default", ""), (0 until arr.length()).map { ReportScope.fromJson(arr.getJSONObject(it)) })
            }.getOrDefault(ReportPrefs("", emptyList()))
        }
    }
}

private suspend fun <T> Task<T>.awaitIt(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
}

/**
 * A person's saved scopes and default. Kept on their own profile, so it follows the account to any
 * phone, and on the phone itself so it still works without a connection.
 */
object ReportPrefsStore {
    private fun uid(): String = FacilityScope.auth().currentUser?.uid.orEmpty()
    private fun localKey(): String = "${FacilityScope.facilityId}_${uid()}"

    private fun readLocal(context: Context): String? =
        context.getSharedPreferences("report_prefs", Context.MODE_PRIVATE).getString(localKey(), null)

    suspend fun load(context: Context): ReportPrefs {
        val local = readLocal(context)
        val id = uid()
        if (id.isBlank()) return ReportPrefs.fromJson(local)
        val remote = runCatching {
            FacilityScope.firestore().collection("users").document(id).get().awaitIt().getString("reportPrefs")
        }.getOrNull()
        return ReportPrefs.fromJson(remote ?: local)
    }

    /** Saves on the phone at once, then on the profile. onRemote tells whether the profile copy worked. */
    fun save(context: Context, prefs: ReportPrefs, onRemote: (Boolean) -> Unit) {
        val json = prefs.toJson()
        context.getSharedPreferences("report_prefs", Context.MODE_PRIVATE).edit().putString(localKey(), json).apply()
        val id = uid()
        if (id.isBlank()) { onRemote(false); return }
        FacilityScope.firestore().collection("users").document(id).update(mapOf("reportPrefs" to json))
            .addOnSuccessListener { onRemote(true) }
            .addOnFailureListener { onRemote(false) }
    }
}
