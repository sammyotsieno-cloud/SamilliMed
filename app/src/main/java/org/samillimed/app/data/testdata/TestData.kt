package org.samillimed.app.data.testdata

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import org.samillimed.app.data.facility.FacilityScope
import org.samillimed.app.data.finance.ExpenseRepository
import org.samillimed.app.data.inventory.DispenseProductInput
import org.samillimed.app.data.inventory.DispenseRequest
import org.samillimed.app.data.inventory.DispenseResult
import org.samillimed.app.data.inventory.DispenseServiceInput
import org.samillimed.app.data.inventory.DispensingRepository
import org.samillimed.app.data.inventory.GoodsReceipt
import org.samillimed.app.data.inventory.GoodsReceiptLine
import org.samillimed.app.data.inventory.InventoryRepository
import org.samillimed.app.data.inventory.PaymentMethod
import org.samillimed.app.data.inventory.ReceiptType
import org.samillimed.app.data.inventory.testClockMillis
import java.time.LocalDate
import java.time.ZoneId
import java.util.Random
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Loads realistic practice data into a TEST facility: the registered products, services, six
 * stock deliveries, a month of bills (cash, M-Pesa, card) and expenses. Everything goes through
 * the app's own save functions, so stock, batches and reports behave exactly as for real entries.
 * Remove it by deleting the test facility.
 */
object TestData {

    private class Seed(
        val name: String,
        val brand: String,
        val type: String,
        val ings: List<Pair<String, String>>,
        val form: String,
        val units: List<Pair<String, Int>>,
        val costKsh: Double,
        val sellKsh: Double,
        val trackExpiry: Boolean = true,
    )

    private val TAB = listOf("Tablet" to 1, "Blister pack" to 10, "Box" to 100)
    private val TAB30 = listOf("Tablet" to 1, "Blister pack" to 10, "Box" to 30)
    private val CAP = listOf("Capsule" to 1, "Blister pack" to 10)
    private val TUBE = listOf("Tube" to 1)
    private val BOTTLE = listOf("Bottle" to 1)
    private val SACHET = listOf("Sachet" to 1, "Box" to 10)

    private fun ing(text: String): List<Pair<String, String>> =
        text.split(";").map { part ->
            val bits = part.split("|")
            bits[0].trim() to bits.getOrElse(1) { "" }.trim()
        }

    private fun med(
        name: String, brand: String, ings: String, form: String,
        units: List<Pair<String, Int>>, cost: Double, sell: Double,
    ) = Seed(name, brand, "Medicine", ing(ings), form, units, cost, sell)

    private val products: List<Seed> = listOf(
        med("ABZ 400mg chewable tablet", "ABZ", "Albendazole|400mg", "Chewable tablet", listOf("Chewable tablet" to 1), 22.0, 40.0),
        med("ABZ 400mg suspension", "ABZ", "Albendazole|400mg", "Suspension", listOf("Suspension" to 1), 90.0, 150.0),
        med("Anusol ointment", "Anusol", "Zinc Oxide|10.75g/100g;Bismuth Subgallate|2.25g/100g;Balsam Peru|1.875g/100g;Bismuth Oxide|0.875g/100g", "Ointment", TUBE, 420.0, 650.0),
        med("Ascorbic Acid tablet", "Ascorbic Acid", "Ascorbic Acid|100mg", "Tablet", TAB, 0.8, 2.0),
        med("Betason cream", "Betason", "Betamethasone|0.1%", "Cream", TUBE, 60.0, 120.0),
        med("Bisacodyl-5 tablet", "Bisacodyl-5", "Bisacodyl|5mg", "Tablet", TAB, 1.5, 4.0),
        med("Bulkot 1% cream", "Bulkot", "Clotrimazole 20g|1%", "Cream", TUBE, 70.0, 150.0),
        med("Celestasafe tablet", "Celestasafe", "Betamethasone|0.25mg;Dexchlorpheniramine Maleate|2mg", "Tablet", TAB30, 8.0, 18.0),
        med("Cetzan-10 tablet", "Cetzan-10", "Cetirizine|10mg", "Tablet", TAB, 1.5, 5.0),
        med("Charco tablet", "Charco", "Activated Charcoal|250mg", "Tablet", listOf("Tablet" to 1, "Box" to 100), 1.2, 4.0),
        med("CHX Gel", "CHX Gel", "Chlorhexidine|4%", "Gel", TUBE, 250.0, 400.0),
        med("Coldcap capsules", "Coldcap", "Paracetamol|400mg;Caffeine Anhydrous|30mg;Pseudoephedrine HCL|30mg;Chlorpheniramine Maleate|4mg", "Capsule", listOf("Capsule" to 1), 3.0, 8.0),
        med("Coldflu capsule", "Coldflu", "Paracetamol|400mg;Chlorphenamine Maleate|4mg;Phenylephrine Hydrochloride|5mg;Caffeine|30mg", "Capsule", CAP, 3.0, 8.0),
        med("Contus-650 tablet", "Contus-650", "Chlorphenamine Maleate|2mg;Phenylephrine Hydrochloride|5mg;Paracetamol|650mg", "Tablet", listOf("Tablet" to 1, "Blister pack" to 10), 4.0, 10.0),
        med("Copred tablet", "Copred", "Copred|5mg", "Tablet", TAB, 1.0, 3.0),
        med("Dazole 1% cream", "Dazole", "Clotrimazole 20g|1%", "Cream", TUBE, 60.0, 130.0),
        med("Deflam 20g cream", "Deflam 20g", "Oil Of Wintergreen|30%;Mentapiperita|10%;Cinnamon Camphora|4%", "Cream", listOf("Cream" to 1), 150.0, 280.0),
        med("Dermazine 1% cream", "Dermazine", "Silver Sulfadiazine 15g|1%", "Cream", TUBE, 180.0, 320.0),
        med("Dexamar tablet", "Dexamar", "Dexamethasone|4mg", "Tablet", TAB, 1.5, 5.0),
        med("Diproson 0.05% cream", "Diproson", "Betamethasone 15g|0.05%", "Cream", TUBE, 90.0, 180.0),
        med("Dlcolax tablet", "Dlcolax", "Bisacodyl|5mg", "Tablet", listOf("Tablet" to 1, "Box" to 30), 6.0, 12.0),
        med("Dolor Gel", "Dolor Gel", "Diclofenac Sodium|1%", "Gel", TUBE, 130.0, 250.0),
        med("Don-A tablet", "Don-A", "Domperidone|10mg", "Tablet", TAB, 2.0, 6.0),
        med("Duphastone tablet", "Duphastone", "Dydogesterone|10mg", "Tablet", listOf("Tablet" to 1, "Blister pack" to 20), 45.0, 80.0),
        med("ENO Sachets", "ENO Fruit Salt", "Sodium Carbonate|10%;Sodium Bicarbonate|45.76%;Citric Acid|43.14%", "Sachet", listOf("Sachet" to 1, "Box" to 48), 12.0, 25.0),
        med("ENO Tablets", "ENO Tablets", "Calcium Carbonate|500mg", "Chewable tablet", TAB, 3.0, 6.0),
        med("Esomod-40 Tablets", "Esomod-40", "Esomeprazole|40mg", "Tablet", TAB30, 6.0, 15.0),
        med("Esomode-20 Tablets", "Esomode-20", "Esomeprazole|20mg", "Tablet", TAB30, 5.0, 12.0),
        med("F-Tab tablet", "F-Tab", "Ephedrine|12mg;Theophylline Anhydrous|120mg", "Tablet", TAB, 1.5, 4.0),
        med("Ferolic-LF tablet", "Ferolic-LF", "Iron|65mg;Folic Acid|0.40mg", "Tablet", TAB, 1.5, 4.0),
        med("Ferrous Sulphate tablet", "Ferrous Sulphate", "Iron|65mg", "Tablet", TAB, 1.0, 3.0),
        med("Fièvrenil infusion", "Fièvrenil", "Paracetamol|1000mg/100ml", "Infusion", BOTTLE, 120.0, 200.0),
        med("Flu-gone capsule", "Flu-gone", "Pseudoephedrine|30mg;Chlorpheniramine Maleate|4mg;Paracetamol|300mg;Caffeine Anhydrous|30mg", "Capsule", CAP, 3.0, 8.0),
        med("Folisure tablet", "Folisure", "Folic Acid|5mg", "Tablet", TAB, 0.8, 2.5),
        med("Funbact-A cream", "Funbact-A", "Clotrimazole|1%;Betamethasone|0.05%;Neomycin Sulphate|0.5%;Chlorocresol|0.1%", "Cream", TUBE, 120.0, 220.0),
        med("IFAS tablet", "IFAS", "Ferrous Sulphate|200mg;Folic Acid|400mcg", "Tablet", listOf("Tablet" to 1, "Box" to 30), 2.0, 5.0),
        med("Just zinc tablet", "Just zinc 20 mg", "Zinc Sulphate|20mg", "Tablet", TAB, 2.0, 6.0),
        med("Lamikot 1% cream", "Lamikot", "Terbinafine Hydrochloride 15g|1%", "Cream", TUBE, 180.0, 320.0),
        med("Medisalant inhaler", "Medisalant", "Salbutamol|100mcg per dose", "Inhaler", listOf("Inhaler" to 1), 250.0, 420.0),
        med("Natoa 100mg tablet", "Natoa", "Mebendazole|100mg", "Tablet", listOf("Tablet" to 1), 6.0, 15.0),
        med("Natoa suspension", "Natoa", "Mebendazole|100mg/5ml", "Suspension", listOf("Suspension" to 1), 70.0, 130.0),
        med("Nazole 2% cream", "Nazole", "Ketoconazole 20gm|2%", "Cream", listOf("Tube" to 1, "Pack" to 10), 110.0, 200.0),
        med("Nifen 20mg tablet", "Nifen", "Nifedipine|20mg", "Tablet", TAB, 3.0, 8.0),
        med("Nilworm 400mg chewable tablet", "Nilworm", "Albendazole|400mg", "Chewable tablet", listOf("Chewable tablet" to 1, "Pack" to 10), 25.0, 45.0),
        med("Nilworm suspension", "Nilworm", "Albendazole|200mg/5ml", "Suspension", listOf("Suspension" to 1, "Pack" to 10), 80.0, 140.0),
        med("Omicap-20 capsule", "Omicap-20", "Omeprazole|20mg", "Capsule", listOf("Tablet" to 1, "Strip" to 10, "Box" to 100), 2.0, 6.0),
        med("Pharmasal ointment", "Pharmasal", "Methyl Nicotinate|1%;Capsicum Oleoresin|0.1%;Methyl Salicylate|5%", "Ointment", TUBE, 90.0, 160.0),
        med("Piriclor tablet", "Piriclor", "Chlorpheniramine|4mg", "Tablet", TAB, 0.5, 2.0),
        med("Prometin-25 tablet", "Prometin-25", "Promethazine|25mg", "Tablet", TAB, 2.0, 6.0),
        med("Racycline Skin Ointment 3%", "Racycline Skin Ointment", "Tetracycline 15g|3%", "Ointment", TUBE, 60.0, 110.0),
        med("Relax sachet", "Relax", "Sodium Bicarbonate|2.243mg/5g;Citric Acid|2.150mg/5g", "Sachet", SACHET, 12.0, 25.0),
        med("Robisolone tablet", "Robisolone", "Prednisolone|5mg", "Tablet", TAB, 1.0, 3.0),
        Seed("Rolltips", "", "Adhesive Bandage", emptyList(), "", listOf("Piece" to 1, "Box" to 100), 4.0, 10.0, trackExpiry = false),
        med("Salbut tablet", "Salbut", "Salbutamol|4mg", "Tablet", TAB, 0.8, 3.0),
        med("Siclofen-Mr", "Siclofen-Mr", "Aceclofenac|100mg;Paracetamol|500mg;Chlorzoxazone|500mg", "Tablet", TAB, 5.0, 12.0),
        med("Sulphur Skin Ointment 10%", "Sulphur Skin Ointment", "Sulphur 15g|10%", "Ointment", TUBE, 70.0, 130.0),
        med("ZOMEP-ES tablet", "ZOMEP-ES 40", "Esomeprazole|40mg", "Tablet", TAB30, 6.0, 15.0),
        // common extras, so the practice stock looks like a real pharmacy
        med("Paracetamol 500mg tablet", "", "Paracetamol|500mg", "Tablet", TAB, 0.8, 2.0),
        med("Amoxicillin 500mg capsule", "", "Amoxicillin|500mg", "Capsule", CAP, 6.0, 15.0),
        med("Metronidazole 400mg tablet", "", "Metronidazole|400mg", "Tablet", TAB, 1.5, 5.0),
        med("Ciprofloxacin 500mg tablet", "", "Ciprofloxacin|500mg", "Tablet", TAB, 4.0, 12.0),
        med("Cotrimoxazole 480mg tablet", "", "Sulfamethoxazole|400mg;Trimethoprim|80mg", "Tablet", TAB, 0.8, 3.0),
        med("Artemether/Lumefantrine 20/120mg tablet", "", "Artemether|20mg;Lumefantrine|120mg", "Tablet", listOf("Tablet" to 1, "Pack" to 24), 10.0, 22.0),
        med("ORS sachet", "", "Oral Rehydration Salts|20.5g", "Sachet", listOf("Sachet" to 1, "Box" to 25), 15.0, 30.0),
        med("Zinc 20mg dispersible tablet", "", "Zinc Sulphate|20mg", "Dispersible tablet", TAB, 3.0, 8.0),
        med("Diclofenac 50mg tablet", "", "Diclofenac Sodium|50mg", "Tablet", TAB, 1.5, 5.0),
        med("Ibuprofen 400mg tablet", "", "Ibuprofen|400mg", "Tablet", TAB, 1.5, 5.0),
        med("Amlodipine 5mg tablet", "", "Amlodipine|5mg", "Tablet", TAB30, 1.2, 4.0),
        med("Metformin 500mg tablet", "", "Metformin|500mg", "Tablet", TAB, 1.0, 4.0),
        Seed("Gauze roll", "", "Gauze", emptyList(), "", listOf("Roll" to 1, "Box" to 20), 40.0, 80.0, trackExpiry = false),
        Seed("Disposable gloves", "", "Gloves", emptyList(), "", listOf("Piece" to 1, "Box" to 100), 8.0, 15.0, trackExpiry = false),
        Seed("Syringe 5ml with needle", "", "Syringe", emptyList(), "", listOf("Piece" to 1, "Box" to 100), 6.0, 15.0, trackExpiry = false),
        Seed("Condoms", "", "Condom", emptyList(), "", listOf("Piece" to 1, "Pack" to 3), 8.0, 20.0, trackExpiry = false),
        Seed("Hand sanitiser 100ml", "", "Hand sanitiser", emptyList(), "", listOf("Bottle" to 1), 70.0, 150.0, trackExpiry = false),
    )

    private val fastNames = setOf(
        "Paracetamol 500mg tablet", "Cetzan-10 tablet", "ENO Sachets", "Ascorbic Acid tablet", "Piriclor tablet",
        "Coldflu capsule", "Flu-gone capsule", "Salbut tablet", "ORS sachet", "Amoxicillin 500mg capsule",
        "Metronidazole 400mg tablet", "Cotrimoxazole 480mg tablet", "Diclofenac 50mg tablet", "Ferrous Sulphate tablet",
        "Folisure tablet", "Artemether/Lumefantrine 20/120mg tablet", "Ibuprofen 400mg tablet", "ENO Tablets",
    )
    private val slowNames = setOf(
        "Anusol ointment", "Dermazine 1% cream", "Medisalant inhaler", "Duphastone tablet", "Funbact-A cream",
        "Lamikot 1% cream", "Fièvrenil infusion", "Deflam 20g cream",
    )
    /** These end up low or out of stock, so the reorder list and alerts have something to show. */
    private val scarceNames = setOf("Duphastone tablet", "Medisalant inhaler", "Dermazine 1% cream", "Anusol ointment", "Fièvrenil infusion")

    private class Svc(val name: String, val code: String, val category: String, val dept: String, val ksh: Long, val lab: Boolean, val specimen: String, val weight: Int)

    private val services = listOf(
        Svc("Consultation - general", "CONS", "Consultation", "Clinic", 500, false, "", 6),
        Svc("Review visit", "REV", "Consultation", "Clinic", 300, false, "", 2),
        Svc("Nurse dressing", "DRESS", "Injections and dressings", "Clinic", 300, false, "", 1),
        Svc("Injection administration", "INJ", "Injections and dressings", "Clinic", 200, false, "", 2),
        Svc("Nebulisation", "NEB", "Procedures", "Clinic", 500, false, "", 1),
        Svc("Suturing - minor wound", "SUT", "Procedures", "Clinic", 1500, false, "", 1),
        Svc("Blood pressure check", "BP", "Screening", "Clinic", 100, false, "", 2),
        Svc("ANC visit", "ANC", "Antenatal care", "Maternal and child health", 700, false, "", 1),
        Svc("Malaria test (RDT)", "MRDT", "Laboratory", "Laboratory", 250, true, "Blood", 4),
        Svc("Random blood sugar", "RBS", "Laboratory", "Laboratory", 200, true, "Blood", 2),
        Svc("Full haemogram (CBC)", "CBC", "Laboratory", "Laboratory", 600, true, "Blood", 1),
        Svc("Haemoglobin", "HB", "Laboratory", "Laboratory", 200, true, "Blood", 1),
        Svc("Urinalysis", "UA", "Laboratory", "Laboratory", 250, true, "Urine", 1),
        Svc("Pregnancy test", "PT", "Laboratory", "Laboratory", 150, true, "Urine", 1),
        Svc("Widal test", "WID", "Laboratory", "Laboratory", 350, true, "Blood", 1),
        Svc("Stool microscopy", "STL", "Laboratory", "Laboratory", 250, true, "Stool", 1),
    )

    // ---- small helpers ------------------------------------------------------------------------

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { if (c.isActive) c.resume(it) }
        addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
    }

    private suspend fun <T> viaCallback(block: (ok: (T) -> Unit, fail: (String) -> Unit) -> Unit): T =
        suspendCancellableCoroutine { c ->
            block(
                { if (c.isActive) c.resume(it) },
                { if (c.isActive) c.resumeWithException(IllegalStateException(it)) },
            )
        }

    private fun millis(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun cents(ksh: Double): Long = Math.round(ksh * 100.0)

    private fun reorderFor(s: Seed): Int = when {
        s.form in listOf("Tablet", "Capsule", "Chewable tablet", "Dispersible tablet") -> 200
        s.form in listOf("Cream", "Gel", "Ointment") -> 12
        s.form in listOf("Suspension", "Infusion") -> 8
        s.form == "Sachet" -> 60
        s.form == "Inhaler" -> 4
        else -> 20
    }

    private val settingsMarker: String get() = FacilityScope.path("settings")

    suspend fun isLoaded(): Boolean =
        FacilityScope.firestore().collection(settingsMarker).document("testData").get().await().exists()

    // ---- the loader ---------------------------------------------------------------------------

    /** Returns a short summary. [progress] is told what is happening. Needs an internet connection. */
    suspend fun load(progress: (String) -> Unit): String {
        val db = FacilityScope.firestore()
        val user = FacilityScope.auth().currentUser?.email.orEmpty()
        if (user.isBlank()) throw IllegalStateException("Sign in first.")
        if (isLoaded()) throw IllegalStateException("Test data was already loaded into this facility.")

        val rnd = Random(2026)
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val days = (30 downTo 1).map { today.minusDays(it.toLong()) }

        // 1. products and services -----------------------------------------------------------
        progress("Registering products and services…")
        val ids = products.indices.map { "tp-%03d".format(it + 1) }
        run {
            val batch = db.batch()
            products.forEachIndexed { i, s ->
                batch.set(
                    db.collection(FacilityScope.path("products")).document(ids[i]),
                    mapOf(
                        "type" to s.type,
                        "name" to s.name,
                        "ingredients" to s.ings.map { mapOf("genericName" to it.first, "strength" to it.second) },
                        "brandName" to s.brand,
                        "dosageForm" to s.form,
                        "description" to "",
                        "units" to s.units.map { mapOf("name" to it.first, "baseQty" to it.second) },
                        "trackExpiry" to s.trackExpiry,
                        "reorderLevel" to reorderFor(s),
                        "active" to true,
                        "createdAtMillis" to now,
                        "createdBy" to user,
                        "updatedAtMillis" to now,
                    ),
                )
            }
            batch.commit().await()
        }
        val svcIds = services.indices.map { "ts-%02d".format(it + 1) }
        run {
            val batch = db.batch()
            services.forEachIndexed { i, s ->
                batch.set(
                    db.collection(FacilityScope.path("services")).document(svcIds[i]),
                    mapOf(
                        "name" to s.name, "code" to s.code, "category" to s.category, "department" to s.dept,
                        "priceCents" to s.ksh * 100L, "notes" to "",
                        "kind" to (if (s.lab) "LAB" else "SERVICE"), "specimen" to s.specimen,
                        "active" to true, "createdAtMillis" to now, "createdBy" to user, "updatedAtMillis" to now,
                    ),
                )
            }
            batch.commit().await()
        }

        // 2. stock deliveries ----------------------------------------------------------------
        val inventory = InventoryRepository()
        val stock = HashMap<String, Long>()   // what can be sold, in the smallest unit

        suspend fun deliver(round: Int, date: LocalDate, supplier: String, which: List<Int>, costFactor: Double) {
            val receivedAt = millis(date, 9, 30)
            which.chunked(20).forEachIndexed { k, chunk ->
                val lines = ArrayList<GoodsReceiptLine>()
                chunk.forEach { i ->
                    val s = products[i]
                    val big = s.units.last()
                    val bigQty = big.second.toLong()
                    val scarce = s.name in scarceNames
                    val qty: Long = when {
                        scarce -> 2L + rnd.nextInt(3)
                        s.units.size > 1 && bigQty >= 100 -> 2L + rnd.nextInt(4)
                        s.units.size > 1 -> 3L + rnd.nextInt(6)
                        round == 1 -> 20L + rnd.nextInt(40)
                        round == 2 -> 10L + rnd.nextInt(20)
                        else -> 6L + rnd.nextInt(10)
                    }
                    val costPerBig = (cents(s.costKsh) * bigQty * costFactor * (0.97 + rnd.nextDouble() * 0.06)).toLong().coerceAtLeast(1L)
                    val sellPerBig = (Math.round(s.sellKsh * bigQty) * 100L).coerceAtLeast(100L)
                    val expiry: Long? = when {
                        !s.trackExpiry -> null
                        round == 1 && s.name == "Coldcap capsules" -> millis(today.plusDays(20), 0, 0)
                        round == 1 && s.name == "Natoa suspension" -> millis(today.plusDays(25), 0, 0)
                        else -> millis(today.plusMonths(8L + rnd.nextInt(16)), 0, 0)
                    }
                    lines += GoodsReceiptLine(
                        productId = ids[i], productNameSnapshot = s.name, productTypeSnapshot = s.type,
                        quantityReceived = qty, receivingUnitName = big.first,
                        baseUnitsPerReceivingUnit = bigQty, baseQuantityReceived = qty * bigQty,
                        batchNumber = "B%d%02d%03d".format(date.year % 100, date.monthValue, 100 + rnd.nextInt(900)),
                        expiryDateMillis = expiry,
                        purchaseCostPerReceivingUnitCents = costPerBig,
                        lineTotalCostCents = costPerBig * qty,
                        sellingPricePerReceivingUnitCents = sellPerBig,
                    )
                    stock[ids[i]] = (stock[ids[i]] ?: 0L) + qty * bigQty
                }
                // one expired batch, so expiry reports have something to show
                if (round == 1 && k == 0) {
                    val i = products.indexOfFirst { it.name == "Funbact-A cream" }
                    if (i in chunk) {
                        lines += GoodsReceiptLine(
                            productId = ids[i], productNameSnapshot = products[i].name, productTypeSnapshot = products[i].type,
                            quantityReceived = 6, receivingUnitName = "Tube", baseUnitsPerReceivingUnit = 1, baseQuantityReceived = 6,
                            batchNumber = "B2501OLD", expiryDateMillis = millis(today.minusDays(12), 0, 0),
                            purchaseCostPerReceivingUnitCents = cents(products[i].costKsh), lineTotalCostCents = cents(products[i].costKsh) * 6,
                            sellingPricePerReceivingUnitCents = cents(products[i].sellKsh),
                        )
                    }
                }
                val receipt = GoodsReceipt(
                    id = "tr-$round-${k + 1}", supplierName = supplier, referenceNumber = "INV-TEST-$round${k + 1}",
                    receivedAtMillis = receivedAt, createdAtMillis = receivedAt, createdBy = user,
                    receiptType = ReceiptType.SUPPLIER,
                    totalCostCents = lines.sumOf { it.lineTotalCostCents }, lineCount = lines.size,
                )
                viaCallback<String> { ok, fail -> inventory.saveReceipt(receipt, lines, ok, fail) }
            }
        }

        val all = products.indices.toList()
        val restock = all.filter { products[it].name !in scarceNames && products[it].name !in slowNames }
        val topUp = all.filter { products[it].name in fastNames }

        progress("Receiving the first delivery…")
        deliver(1, days[0].minusDays(1), "Nairobi Pharma Distributors (test)", all, 1.0)

        // 3. two weeks of bills and expenses -------------------------------------------------
        val dispensing = DispensingRepository()
        val expenses = ExpenseRepository()
        val weighted = all.map { i ->
            val w = when (products[i].name) { in fastNames -> 6; in slowNames -> 1; else -> 2 }
            i to w
        }
        val svcWeighted = services.indices.map { it to services[it].weight }

        fun <T> pick(items: List<Pair<T, Int>>): T {
            val total = items.sumOf { it.second }
            var r = rnd.nextInt(total)
            for ((item, w) in items) { r -= w; if (r < 0) return item }
            return items.last().first
        }

        var billNo = 0; var bills = 0; var failed = 0; var expenseNo = 0
        var salesCents = 0L

        for ((dayIndex, date) in days.withIndex()) {
            when (dayIndex) {
                5 -> { progress("Day 6: delivery…"); deliver(3, date, "Nairobi Pharma Distributors (test)", topUp, 1.02) }
                10 -> { progress("Day 11: delivery…"); deliver(2, date, "Coast Medical Supplies (test)", restock, 1.04) }
                15 -> { progress("Day 16: delivery…"); deliver(4, date, "Nairobi Pharma Distributors (test)", topUp, 1.05) }
                20 -> { progress("Day 21: delivery…"); deliver(5, date, "Coast Medical Supplies (test)", restock, 1.07) }
                25 -> { progress("Day 26: delivery…"); deliver(6, date, "Nairobi Pharma Distributors (test)", topUp, 1.09) }
            }

            val weekend = date.dayOfWeek.value >= 6
            val target = if (weekend) 5 + rnd.nextInt(5) else 9 + rnd.nextInt(7)
            for (b in 1..target) {
                progress("Day ${dayIndex + 1} of ${days.size}: bill $b of $target…")
                val prods = ArrayList<DispenseProductInput>()
                val used = HashSet<Int>()
                val serviceOnly = rnd.nextInt(100) < 15
                val lineCount = if (serviceOnly) 0 else pick(listOf(1 to 35, 2 to 35, 3 to 20, 4 to 10))
                var tries = 0
                while (prods.size < lineCount && tries < 12) {
                    tries++
                    val i = pick(weighted)
                    if (i in used) continue
                    val s = products[i]
                    val usePack = s.units.size > 1 && rnd.nextInt(100) < 25
                    val unit = if (usePack) s.units[1] else s.units[0]
                    val qty: Long = when {
                        usePack -> 1L + rnd.nextInt(2)
                        s.form in listOf("Tablet", "Capsule", "Chewable tablet", "Dispersible tablet") ->
                            listOf(6L, 10L, 12L, 14L, 15L, 20L, 21L, 30L)[rnd.nextInt(8)]
                        else -> 1L + rnd.nextInt(2)
                    }
                    val baseNeeded = qty * unit.second
                    if ((stock[ids[i]] ?: 0L) < baseNeeded) continue
                    used += i
                    stock[ids[i]] = (stock[ids[i]] ?: 0L) - baseNeeded
                    val price = (Math.round(s.sellKsh * unit.second) * 100L).coerceAtLeast(100L)
                    prods += DispenseProductInput(ids[i], s.name, s.type, qty, unit.first, unit.second.toLong(), price)
                }
                val svcs = ArrayList<DispenseServiceInput>()
                val wantServices = serviceOnly || rnd.nextInt(100) < 35
                if (wantServices) {
                    val n = if (rnd.nextInt(100) < 25) 2 else 1
                    val chosen = HashSet<Int>()
                    repeat(n) {
                        val j = pick(svcWeighted)
                        if (chosen.add(j)) {
                            val sv = services[j]
                            svcs += DispenseServiceInput(svcIds[j], sv.name, sv.category, sv.dept, 1, sv.ksh * 100L)
                        }
                    }
                }
                if (prods.isEmpty() && svcs.isEmpty()) continue

                val total = prods.sumOf { it.priceCents * it.quantity } + svcs.sumOf { it.priceCents * it.quantity }
                val pm = rnd.nextInt(100).let { r -> when { r < 58 -> PaymentMethod.CASH; r < 91 -> PaymentMethod.MPESA; r < 97 -> PaymentMethod.CARD; else -> PaymentMethod.OTHER } }
                val received = if (pm == PaymentMethod.CASH) ((total + 4999) / 5000) * 5000 else total
                billNo++
                val req = DispenseRequest(
                    id = "tb-%04d".format(billNo), products = prods, services = svcs,
                    paymentMethod = pm, amountReceivedCents = received, label = "",
                )
                testClockMillis = millis(date, 8 + rnd.nextInt(11), rnd.nextInt(60))
                var saved = false
                var attempt = 0
                while (!saved && attempt < 3) {
                    attempt++
                    try {
                        viaCallback<DispenseResult> { ok, fail -> dispensing.saveDispensing(req, ok, fail) }
                        saved = true
                    } catch (e: Exception) {
                        if (attempt >= 3 || e.message?.contains("same moment") != true) break
                    }
                }
                testClockMillis = null
                if (saved) { bills++; salesCents += total } else {
                    failed++
                    // the stock was reserved in our plan only, so give it back
                    prods.forEach { p -> stock[p.productId] = (stock[p.productId] ?: 0L) + p.quantity * p.baseUnitsPerUnit }
                }
            }

            // expenses for the day
            val dateKey = date.toString()
            suspend fun spend(category: String, ksh: Long, note: String, method: String) {
                expenseNo++
                try {
                    viaCallback<Unit> { ok, fail ->
                        expenses.addExpense("te-%03d".format(expenseNo), dateKey, ksh * 100L, category, note, method, { ok(Unit) }, fail)
                    }
                } catch (_: Exception) { }
            }
            if (dayIndex == 0) spend("Rent", 25000, "Monthly rent (test)", PaymentMethod.MPESA)
            if (dayIndex == 29) spend("Salaries", 30000, "Staff salaries (test)", PaymentMethod.CASH)
            if (dayIndex == 3 || dayIndex == 10 || dayIndex == 17 || dayIndex == 24) spend("Electricity and water", 1800, "Utilities (test)", PaymentMethod.MPESA)
            if (rnd.nextInt(100) < 60) spend("Transport", 200L + rnd.nextInt(6) * 100L, "Delivery by boda (test)", PaymentMethod.CASH)
            if (rnd.nextInt(100) < 30) spend("Supplies", 400L + rnd.nextInt(17) * 100L, "Packaging and stationery (test)", PaymentMethod.CASH)
            if (rnd.nextInt(100) < 15) spend("Airtime and internet", 100L + rnd.nextInt(5) * 100L, "Airtime (test)", PaymentMethod.MPESA)
        }

        db.collection(settingsMarker).document("testData")
            .set(mapOf("loadedAtMillis" to now, "loadedBy" to user, "bills" to bills)).await()
        return "Loaded ${products.size} products, ${services.size} services, 6 stock deliveries, $bills bills " +
            "(KSh ${"%,d".format(salesCents / 100)}) and $expenseNo expenses over 30 days." +
            if (failed > 0) " $failed bills could not be saved and were skipped." else ""
    }
}
