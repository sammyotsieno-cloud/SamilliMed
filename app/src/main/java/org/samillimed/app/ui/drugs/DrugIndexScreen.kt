package org.samillimed.app.ui.drugs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.samillimed.app.data.drugs.Drug
import org.samillimed.app.data.drugs.DrugCategory
import org.samillimed.app.data.drugs.DrugIndex
import org.samillimed.app.ui.common.LoadingState
import org.samillimed.app.ui.common.ScreenHeader
import org.samillimed.app.ui.common.SearchField
import org.samillimed.app.ui.notebook.DashedRule
import org.samillimed.app.ui.notebook.MonoLabel
import org.samillimed.app.ui.notebook.NoteText
import org.samillimed.app.ui.theme.NotebookSerif
import org.samillimed.app.ui.theme.SamilliTheme
import org.samillimed.app.ui.theme.desk
import org.samillimed.app.ui.theme.hand
import org.samillimed.app.ui.theme.ink
import org.samillimed.app.ui.theme.page
import org.samillimed.app.ui.theme.pageEdge
import org.samillimed.app.ui.theme.pencil
import org.samillimed.app.ui.theme.stampAmber
import org.samillimed.app.ui.theme.tagEdge
import org.samillimed.app.ui.theme.tagPaper

private const val DRUG = "drug:"

/**
 * The Drug Index: a reference shelf. Broad classes open into groups, groups into drugs, and each
 * drug has a profile. Works offline: everything comes from a file inside the app.
 */
@Composable
fun DrugIndexScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val index by produceState<DrugIndex?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { DrugIndex.load(context) }.getOrNull() }
    }
    val c = SamilliTheme.colors

    // "" is the top; a group id; or "drug:<id>".
    var node by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }

    val idx = index
    fun goUp() {
        when {
            node.startsWith(DRUG) -> node = idx?.drug(node.removePrefix(DRUG))?.category ?: ""
            node.isNotEmpty() -> node = idx?.category(node)?.parent ?: ""
            query.isNotEmpty() -> query = ""
        }
    }
    BackHandler(enabled = node.isNotEmpty() || query.isNotEmpty()) { goUp() }

    val drug = if (node.startsWith(DRUG)) idx?.drug(node.removePrefix(DRUG)) else null
    val category = if (node.isNotEmpty() && !node.startsWith(DRUG)) idx?.category(node) else null
    val title = when {
        drug != null -> drug.name
        category != null -> category.name
        else -> "Drug Index"
    }
    val subtitle = when {
        drug != null -> idx?.trail(drug.category)?.joinToString(" › ") { it.name }
        category != null -> idx?.trail(category.parent)?.joinToString(" › ") { it.name }?.ifEmpty { null }
        else -> "Classes, uses and doses at a glance"
    }

    Column(modifier.fillMaxSize().background(c.page)) {
        ScreenHeader(
            title = title,
            subtitle = subtitle,
            onBack = { if (node.isEmpty() && query.isEmpty()) onBack() else goUp() },
        )
        when {
            idx == null -> LoadingState()
            drug != null -> Profile(drug)
            else -> Browse(
                index = idx,
                category = category,
                query = query,
                onQuery = { query = it },
                onOpenCategory = { node = it },
                onOpenDrug = { node = DRUG + it },
            )
        }
    }
}

// ---- browsing -----------------------------------------------------------------------------------

@Composable
private fun Browse(
    index: DrugIndex,
    category: DrugCategory?,
    query: String,
    onQuery: (String) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenDrug: (String) -> Unit,
) {
    val c = SamilliTheme.colors
    val parentId = category?.id ?: ""
    val groups = index.children(parentId)
    val drugs = if (category != null) index.drugsIn(category.id) else emptyList()
    val results = index.search(query)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SearchField(value = query, onValueChange = onQuery, placeholder = "Search a drug or a use")
        if (category == null && query.isBlank()) Banner()

        if (query.isNotBlank()) {
            MonoLabel(if (results.isEmpty()) "No match" else "${results.size} found")
            results.forEach { d ->
                IndexRow(d.name, d.summary, null) { onOpenDrug(d.id) }
            }
        } else {
            if (category != null && category.summary.isNotBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(c.desk, RoundedCornerShape(12.dp))
                        .border(1.dp, c.pageEdge, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                ) { NoteText(category.summary, size = 14f) }
            }
            if (groups.isNotEmpty()) {
                MonoLabel(if (category == null) "Classes" else "Groups")
                groups.forEach { g ->
                    val n = index.count(g.id)
                    IndexRow(g.name, g.summary, if (n == 1) "1 drug" else "$n drugs") { onOpenCategory(g.id) }
                }
            }
            if (drugs.isNotEmpty()) {
                MonoLabel("Drugs")
                drugs.forEach { d -> IndexRow(d.name, d.summary, null) { onOpenDrug(d.id) } }
            }
        }
    }
}

@Composable
private fun IndexRow(title: String, detail: String, tag: String?, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(c.desk, shape)
            .border(1.dp, c.pageEdge, shape)
            .clickable(onClickLabel = "Open $title", role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    maxLines = 2,
                    style = TextStyle(
                        fontFamily = NotebookSerif,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = c.pencil,
                    ),
                )
            }
        }
        if (tag != null) MonoLabel(tag, color = c.hand)
        Text("›", style = TextStyle(color = c.hand, fontSize = 22.sp, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun Banner() {
    val c = SamilliTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .background(c.tagPaper, shape)
            .border(1.dp, c.tagEdge, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        NoteText(
            "A quick-review summary drafted by AI. It has not been checked by a pharmacist. " +
                "Confirm doses against the product label and current Kenyan guidelines. " +
                "Lines marked Verify need checking.",
            size = 12.5f,
            color = c.pencil,
        )
    }
}

// ---- a drug's profile ---------------------------------------------------------------------------

@Composable
private fun Profile(d: Drug) {
    val c = SamilliTheme.colors
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        NoteText(d.summary, size = 15f, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Banner()
        Spacer(Modifier.height(8.dp))

        Section("Used for", true) { Bullets(d.indications) }
        Section("Adult dose", true) { Bullets(d.adultDose) }
        Section("Children's dose", true) { Bullets(d.paediatricDose) }
        if (d.renalHepaticDose.isNotBlank()) Section("Kidney and liver", false) { Para(d.renalHepaticDose) }
        Section("How it works", false) { Para(d.mechanism) }
        Section("What it does in the body", false) {
            Para(d.pharmacodynamics)
            Para(d.pharmacokinetics, label = "Absorption, spread and removal")
        }
        if (d.sensitiveOrganisms.isNotEmpty()) {
            Section("Organisms it covers", false) {
                Bullets(d.sensitiveOrganisms)
                if (d.resistance.isNotBlank()) Para(d.resistance, label = "Resistance")
            }
        }
        Section("Do not use if", false) { Bullets(d.contraindications) }
        Section("Take care", false) { Bullets(d.cautions) }
        Section("Side effects", false) { Bullets(d.sideEffects) }
        Section("Interactions", false) { Bullets(d.interactions) }
        Section("Pregnancy and breastfeeding", false) { Para(d.pregnancyLactation) }
        Section("Tell the patient", false) { Bullets(d.counselling) }
        Section("Forms and storage", false) {
            Bullets(d.forms)
            if (d.storage.isNotBlank()) Para(d.storage, label = "Storage")
        }
        Section("Sources", false) { Bullets(d.sources) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Section(title: String, startOpen: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = SamilliTheme.colors
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = if (open) "Close $title" else "Open $title", role = Role.Button) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = NotebookSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = c.hand,
                ),
            )
            Text(if (open) "−" else "+", style = TextStyle(color = c.hand, fontSize = 22.sp, fontWeight = FontWeight.Bold))
        }
        if (open) {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
        DashedRule()
    }
}

@Composable
private fun Para(text: String, label: String? = null) {
    if (text.isBlank()) return
    val c = SamilliTheme.colors
    Column {
        if (label != null) MonoLabel(label)
        Line(text, c.ink)
    }
}

@Composable
private fun Bullets(items: List<String>) {
    val c = SamilliTheme.colors
    items.forEach { item ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("•", style = TextStyle(color = c.hand, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Box(Modifier.weight(1f)) { Line(item, c.ink) }
        }
    }
}

/** One line of text. A "Verify:" part is shown in amber so it cannot be missed. */
@Composable
private fun Line(text: String, color: androidx.compose.ui.graphics.Color) {
    val c = SamilliTheme.colors
    val at = text.indexOf("Verify:")
    val styled = buildAnnotatedString {
        if (at < 0) {
            append(text)
        } else {
            append(text.substring(0, at))
            withStyle(SpanStyle(color = c.stampAmber, fontWeight = FontWeight.Bold)) { append(text.substring(at)) }
        }
    }
    Text(
        styled,
        style = TextStyle(
            fontFamily = NotebookSerif,
            fontSize = 14.5.sp,
            lineHeight = 21.sp,
            color = color,
        ),
    )
}
