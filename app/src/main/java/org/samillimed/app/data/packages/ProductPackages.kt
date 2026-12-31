package org.samillimed.app.data.packages

import com.google.firebase.firestore.ListenerRegistration
import org.json.JSONArray
import org.json.JSONObject
import org.samillimed.app.data.catalog.CatalogRepository
import org.samillimed.app.data.catalog.Ingredient
import org.samillimed.app.data.catalog.ListType
import org.samillimed.app.data.catalog.Product
import org.samillimed.app.data.catalog.ProductUnit
import org.samillimed.app.data.facility.FacilityScope
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** A set of products the owner sends to a facility. No prices, stock or costs travel with it. */
class PackageOffer(
    val id: String,
    val name: String,
    val count: Int,
    val sentBy: String,
    val sentAtMillis: Long,
    val productsJson: String,
)

object ProductPackages {
    private const val FACILITY_ID = "main"
    private const val COLLECTION = "packageOffers"
    private const val CHUNK = 400

    // ---------- making and reading a package ----------

    fun toJson(products: List<Product>): String {
        val arr = JSONArray()
        products.filter { it.active && it.name.isNotBlank() }.forEach { p ->
            arr.put(
                JSONObject()
                    .put("type", p.type).put("name", p.name).put("brand", p.brandName).put("form", p.dosageForm)
                    .put("desc", p.description).put("expiry", p.trackExpiry).put("reorder", p.reorderLevel)
                    .put("ing", JSONArray(p.ingredients.map { JSONObject().put("g", it.genericName).put("s", it.strength) }))
                    .put("units", JSONArray(p.units.map { JSONObject().put("n", it.name).put("q", it.baseQty) })),
            )
        }
        return arr.toString()
    }

    fun fromJson(text: String): List<Product> {
        val arr = runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val ing = o.optJSONArray("ing") ?: JSONArray()
            val units = o.optJSONArray("units") ?: JSONArray()
            Product(
                type = o.optString("type").ifBlank { "Medicine" },
                name = name,
                ingredients = (0 until ing.length()).map { ing.getJSONObject(it).let { x -> Ingredient(x.optString("g"), x.optString("s")) } },
                brandName = o.optString("brand"),
                dosageForm = o.optString("form"),
                description = o.optString("desc"),
                units = (0 until units.length()).map { units.getJSONObject(it).let { x -> ProductUnit(x.optString("n"), x.optInt("q", 1).coerceAtLeast(1)) } },
                trackExpiry = o.optBoolean("expiry", true),
                reorderLevel = o.optInt("reorder", 0),
                active = true,
            )
        }
    }

    // ---------- owner: send to a facility's own project ----------

    private fun s(v: String) = JSONObject().put("stringValue", v)
    private fun n(v: Long) = JSONObject().put("integerValue", v.toString())

    /** Writes the offer(s) into the facility's database with the owner's Google sign-in. Returns how many offers were written. */
    fun send(token: String, projectId: String, packageName: String, sentBy: String, products: List<Product>): Int {
        val list = products.filter { it.active && it.name.isNotBlank() }
        require(list.isNotEmpty()) { "There are no products to send." }
        val parts = list.chunked(CHUNK)
        parts.forEachIndexed { i, part ->
            val id = UUID.randomUUID().toString().replace("-", "").take(20)
            val label = if (parts.size > 1) "$packageName (part ${i + 1} of ${parts.size})" else packageName
            val body = JSONObject().put("fields", JSONObject()
                .put("name", s(label)).put("status", s("pending")).put("count", n(part.size.toLong()))
                .put("sentBy", s(sentBy)).put("sentAtMillis", n(System.currentTimeMillis()))
                .put("productsJson", s(toJson(part)))).toString()
            val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/facilities/$FACILITY_ID/$COLLECTION/$id"
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 30_000; c.readTimeout = 60_000
                c.requestMethod = "POST"
                c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("X-Goog-User-Project", projectId)
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
                val code = c.responseCode
                if (code !in 200..299) {
                    val text = (c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Google said $code: ${text.take(160)}")
                }
            } finally {
                c.disconnect()
            }
        }
        return parts.size
    }

    // ---------- admin: see, accept, reject ----------

    fun listen(onChange: (List<PackageOffer>) -> Unit): ListenerRegistration =
        FacilityScope.firestore().collection(FacilityScope.path(COLLECTION)).whereEqualTo("status", "pending")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                onChange(
                    snap.documents.map { d ->
                        PackageOffer(
                            id = d.id, name = d.getString("name").orEmpty(), count = (d.getLong("count") ?: 0L).toInt(),
                            sentBy = d.getString("sentBy").orEmpty(), sentAtMillis = d.getLong("sentAtMillis") ?: 0L,
                            productsJson = d.getString("productsJson").orEmpty(),
                        )
                    }.sortedBy { it.sentAtMillis },
                )
            }

    private fun decide(id: String, status: String, added: Int, skipped: Int) {
        FacilityScope.firestore().collection(FacilityScope.path(COLLECTION)).document(id).update(
            mapOf(
                "status" to status,
                "decidedBy" to FacilityScope.auth().currentUser?.email.orEmpty(),
                "decidedAtMillis" to System.currentTimeMillis(),
                "added" to added,
                "skipped" to skipped,
            ),
        )
    }

    fun reject(offer: PackageOffer) = decide(offer.id, "rejected", 0, 0)

    /** Adds the products whose name is not there yet, and the dropdown values they need. Returns (added, skipped). */
    fun accept(
        offer: PackageOffer,
        repo: CatalogRepository,
        existing: List<Product>,
        listOf: (String) -> List<String>,
    ): Pair<Int, Int> {
        val have = existing.map { it.name.trim().lowercase() }.toMutableSet()
        var added = 0
        var skipped = 0
        fromJson(offer.productsJson).forEach { p ->
            if (!have.add(p.name.trim().lowercase())) { skipped++; return@forEach }
            repo.saveProduct(p)
            added++
            if (p.dosageForm.isNotBlank()) repo.addToList(ListType.DOSAGE_FORMS, p.dosageForm, listOf(ListType.DOSAGE_FORMS))
            if (p.type.isNotBlank()) repo.addToList(ListType.PRODUCT_TYPES, p.type, listOf(ListType.PRODUCT_TYPES))
            p.units.forEach { u -> if (u.name.isNotBlank()) repo.addToList(ListType.UNITS, u.name, listOf(ListType.UNITS)) }
        }
        decide(offer.id, "accepted", added, skipped)
        return added to skipped
    }
}
