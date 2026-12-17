package org.samillimed.app.data.drugs

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A group in the index: a broad class, or a narrower group inside it. */
class DrugCategory(val id: String, val parent: String, val name: String, val summary: String)

/** One drug's reference profile. Lists may be empty when a field does not apply. */
class Drug(
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val forms: List<String>,
    val mechanism: String,
    val pharmacodynamics: String,
    val pharmacokinetics: String,
    val indications: List<String>,
    val contraindications: List<String>,
    val cautions: List<String>,
    val sensitiveOrganisms: List<String>,
    val resistance: String,
    val adultDose: List<String>,
    val paediatricDose: List<String>,
    val renalHepaticDose: String,
    val sideEffects: List<String>,
    val interactions: List<String>,
    val pregnancyLactation: String,
    val counselling: List<String>,
    val storage: String,
    val sources: List<String>,
)

/** The whole index, read from the file bundled in the app, so it works with no internet. */
class DrugIndex(val categories: List<DrugCategory>, val drugs: List<Drug>) {
    private val byId = categories.associateBy { it.id }
    private val drugById = drugs.associateBy { it.id }

    fun category(id: String): DrugCategory? = byId[id]
    fun drug(id: String): Drug? = drugById[id]
    fun children(parent: String): List<DrugCategory> = categories.filter { it.parent == parent }
    fun drugsIn(category: String): List<Drug> = drugs.filter { it.category == category }.sortedBy { it.name }

    /** Drugs in this group or anywhere below it. */
    fun count(category: String): Int {
        var n = drugsIn(category).size
        children(category).forEach { n += count(it.id) }
        return n
    }

    /** The names of the groups above a drug or group, broadest first. */
    fun trail(categoryId: String): List<DrugCategory> {
        val out = ArrayList<DrugCategory>()
        var c = byId[categoryId]
        while (c != null) {
            out.add(0, c)
            c = byId[c.parent]
        }
        return out
    }

    /** Matches on name first, then group name, summary and indications. */
    fun search(query: String): List<Drug> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val starts = ArrayList<Drug>()
        val others = ArrayList<Drug>()
        drugs.forEach { d ->
            val name = d.name.lowercase()
            when {
                name.startsWith(q) -> starts.add(d)
                name.contains(q) ||
                    (byId[d.category]?.name?.lowercase()?.contains(q) == true) ||
                    d.summary.lowercase().contains(q) ||
                    d.indications.any { it.lowercase().contains(q) } -> others.add(d)
            }
        }
        return starts.sortedBy { it.name } + others.sortedBy { it.name }
    }

    companion object {
        fun load(context: Context): DrugIndex {
            val text = context.assets.open("drug_index.json").bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val cats = root.getJSONArray("categories").objects().map {
                DrugCategory(it.optString("id"), it.optString("parent"), it.optString("name"), it.optString("summary"))
            }
            val drugs = root.getJSONArray("drugs").objects().map {
                Drug(
                    id = it.optString("id"),
                    name = it.optString("name"),
                    category = it.optString("category"),
                    summary = it.optString("summary"),
                    forms = it.strings("forms"),
                    mechanism = it.optString("mechanism"),
                    pharmacodynamics = it.optString("pharmacodynamics"),
                    pharmacokinetics = it.optString("pharmacokinetics"),
                    indications = it.strings("indications"),
                    contraindications = it.strings("contraindications"),
                    cautions = it.strings("cautions"),
                    sensitiveOrganisms = it.strings("sensitiveOrganisms"),
                    resistance = it.optString("resistance"),
                    adultDose = it.strings("adultDose"),
                    paediatricDose = it.strings("paediatricDose"),
                    renalHepaticDose = it.optString("renalHepaticDose"),
                    sideEffects = it.strings("sideEffects"),
                    interactions = it.strings("interactions"),
                    pregnancyLactation = it.optString("pregnancyLactation"),
                    counselling = it.strings("counselling"),
                    storage = it.optString("storage"),
                    sources = it.strings("sources"),
                )
            }
            return DrugIndex(cats, drugs)
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

        private fun JSONObject.strings(key: String): List<String> {
            val a = optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
        }
    }
}
