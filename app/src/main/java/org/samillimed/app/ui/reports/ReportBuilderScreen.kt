package org.samillimed.app.ui.reports

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.samillimed.app.data.catalog.Catalog
import org.samillimed.app.data.facility.Permission
import org.samillimed.app.data.facility.Permissions
import org.samillimed.app.data.reports.Period
import org.samillimed.app.data.reports.PeriodKind
import org.samillimed.app.data.reports.currentLetterhead
import org.samillimed.app.data.reports.parseDay
import org.samillimed.app.data.reports.periodFor
import org.samillimed.app.data.reports.pdf.CHART_BAR
import org.samillimed.app.data.reports.pdf.CHART_LINE
import org.samillimed.app.data.reports.pdf.CHART_PIE
import org.samillimed.app.data.reports.pdf.CHART_TABLE
import org.samillimed.app.data.reports.pdf.RANK_MARGIN
import org.samillimed.app.data.reports.pdf.ranks
import org.samillimed.app.data.reports.pdf.RANK_PROFIT
import org.samillimed.app.data.reports.pdf.RANK_QTY
import org.samillimed.app.data.reports.pdf.ReportPdfBuilder
import org.samillimed.app.data.reports.pdf.ReportPresets
import org.samillimed.app.data.reports.pdf.ReportPrefs
import org.samillimed.app.data.reports.pdf.ReportPrefsStore
import org.samillimed.app.data.reports.pdf.ReportScope
import org.samillimed.app.data.reports.pdf.Topic
import org.samillimed.app.data.reports.pdf.loadReportData
import org.samillimed.app.ui.common.FormTextField
import org.samillimed.app.ui.common.LoadingState
import org.samillimed.app.ui.common.ScreenHeader
import org.samillimed.app.ui.inventory.InvChip
import org.samillimed.app.ui.inventory.InvHeaderPill
import org.samillimed.app.ui.theme.SamilliTheme
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val builderDayInput: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private const val MAX_DAYS = 93L

/** Pick a period and what to put in it, then make a PDF report with the facility's letterhead. */
@Composable
fun ReportBuilderScreen(
    catalog: Catalog,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SamilliTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val showCosts = Permissions.can(Permission.VIEW_COSTS)
    val canExpenses = Permissions.can(Permission.EXPENSES)

    var prefs by remember { mutableStateOf(ReportPrefs("", emptyList())) }
    var loadedPrefs by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(PeriodKind.MONTH) }
    var customFrom by remember { mutableStateOf<LocalDate?>(null) }
    var customTo by remember { mutableStateOf<LocalDate?>(null) }
    var showCustom by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(ReportPresets.all.first()) }
    var scopeLabel by remember { mutableStateOf(ReportPresets.all.first().name) }
    var showSaveName by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pdf by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var totalPages by remember { mutableStateOf(0) }
    var lastData by remember { mutableStateOf<org.samillimed.app.data.reports.pdf.ReportData?>(null) }

    LaunchedEffect(Unit) {
        val p = ReportPrefsStore.load(context)
        prefs = p
        val d = if (p.defaultName.isNotBlank()) p.find(p.defaultName) else null
        if (d != null) { current = d; scopeLabel = d.name }
        loadedPrefs = true
    }

    val period: Period = periodFor(kind, today, customFrom, customTo)

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = pdf
        if (uri != null && f != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            }.isSuccess
            Toast.makeText(context, if (ok) "Report saved" else "Could not save the file", Toast.LENGTH_LONG).show()
        }
    }

    fun savePrefs(newPrefs: ReportPrefs, okText: String) {
        prefs = newPrefs
        ReportPrefsStore.save(context, newPrefs) { remote ->
            Toast.makeText(
                context,
                if (remote) okText else "$okText on this phone. It could not be saved to your profile yet.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun generate() {
        val s = current.copy(name = scopeLabel).allowed(showCosts, canExpenses)
        if (s.topics.isEmpty()) { message = "Pick at least one topic."; return }
        message = null
        busy = true
        scope.launch {
            val head = currentLetterhead(context)
            try {
                val file = withContext(Dispatchers.IO) {
                    val data = loadReportData(period, s)
                    lastData = data
                    withContext(Dispatchers.Default) {
                        ReportPdfBuilder(context, head, s, data, catalog, showCosts, canExpenses).build()
                    }
                }
                val rendered = withContext(Dispatchers.IO) { renderPages(file) }
                pdf = file
                pages = rendered.first
                totalPages = rendered.second
            } catch (e: Exception) {
                message = "Could not make the report: ${e.message ?: "unknown error"}. Check your connection and try again."
            } finally {
                busy = false
            }
        }
    }

    BackHandler(enabled = pdf != null) { pdf = null; pages = emptyList() }

    val file = pdf
    if (file != null) {
        Column(modifier.fillMaxSize().background(c.background)) {
            ScreenHeader(
                title = "Report ready",
                subtitle = "$totalPages page" + (if (totalPages == 1) "" else "s") + " · " + period.title(),
                onBack = { pdf = null; pages = emptyList() },
                actions = {
                    InvHeaderPill("Share") {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Share report"))
                    }
                    InvHeaderPill("Image") {
                        val d = lastData
                        if (d == null) {
                            Toast.makeText(context, "Make the report again first", Toast.LENGTH_SHORT).show()
                        } else {
                            val head2 = currentLetterhead(context)
                            scope.launch {
                                val img = runCatching {
                                    withContext(Dispatchers.Default) {
                                        org.samillimed.app.data.reports.pdf.ReportImageBuilder(context, head2, d, catalog, showCosts, canExpenses).build()
                                    }
                                }.getOrNull()
                                if (img == null) {
                                    Toast.makeText(context, "Could not make the image", Toast.LENGTH_LONG).show()
                                } else {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", img)
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share summary image"))
                                }
                            }
                        }
                    }
                    InvHeaderPill("Save") { saveLauncher.launch(file.name) }
                },
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pages.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Report page",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).border(1.dp, c.cardBorder, RoundedCornerShape(4.dp)),
                    )
                }
                if (totalPages > pages.size) {
                    Text("Showing the first ${pages.size} pages here. Share or save for the whole report.", color = c.textSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(navBottom + 12.dp))
            }
        }
        return
    }

    Column(modifier.fillMaxSize().background(c.background)) {
        ScreenHeader(title = "PDF report", subtitle = "Choose the period, then what to include", onBack = onBack)
        if (busy || !loadedPrefs) {
            LoadingState()
            return@Column
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Heading("1. Period")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodKind.values().forEach { k ->
                    val text = if (k == PeriodKind.CUSTOM && kind == PeriodKind.CUSTOM) "Custom: " + period.title() else k.label
                    InvChip(text, k == kind) { if (k == PeriodKind.CUSTOM) showPicker = true else kind = k }
                }
            }
            Text(period.title(), color = c.textSecondary, fontSize = 12.sp)

            Heading("2. What to include")
            Text("Quick picks, and the ones you saved:", color = c.textSecondary, fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (ReportPresets.all + prefs.saved).forEach { p ->
                    val mark = if (p.name == prefs.defaultName) " ★" else ""
                    InvChip(p.name + mark, p.name == scopeLabel) { current = p; scopeLabel = p.name }
                }
            }

            Text("Topics", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Topic.values().forEach { t ->
                val blocked = (t.needsCosts && !showCosts) || (t.needsExpenses && !canExpenses)
                val on = t.key in current.topics && !blocked
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .border(1.dp, if (on) c.accentText else c.cardBorder, RoundedCornerShape(10.dp))
                        .clickable(enabled = !blocked) {
                            current = current.copy(topics = if (on) current.topics - t.key else (current.topics + t.key))
                            scopeLabel = "Custom"
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (on) c.accentText else c.background)
                            .border(1.dp, if (on) c.accentText else c.cardBorder, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Text("✓", color = c.background, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(t.title, color = if (blocked) c.textSecondary else c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (blocked) "Not allowed for your account" else t.detail,
                            color = c.textSecondary, fontSize = 12.sp,
                        )
                    }
                }
            }

            if (Topic.TOP_SELLERS.key in current.topics) {
                Text("Top sellers", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("How many", color = c.textSecondary, fontSize = 13.sp)
                    Stepper("−") { current = current.copy(topN = (current.topN - 5).coerceAtLeast(5)); scopeLabel = "Custom" }
                    Text(current.topN.toString(), color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Stepper("+") { current = current.copy(topN = (current.topN + 5).coerceAtMost(50)); scopeLabel = "Custom" }
                }
                Text("Lists to include (tick one or more)", color = c.textSecondary, fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ranks = current.ranks()
                    fun toggle(r: String) {
                        val now = if (r in ranks) ranks - r else ranks + r
                        if (now.isNotEmpty()) { current = current.copy(rankBy = now.joinToString(",")); scopeLabel = "Custom" }
                    }
                    InvChip("Quantity sold", RANK_QTY in ranks) { toggle(RANK_QTY) }
                    if (showCosts) {
                        InvChip("Total profit", RANK_PROFIT in ranks) { toggle(RANK_PROFIT) }
                        InvChip("% profit", RANK_MARGIN in ranks) { toggle(RANK_MARGIN) }
                    }
                }
                if (!showCosts) Text("Profit rankings are not available to your account.", color = c.textSecondary, fontSize = 12.sp)
            }

            Text("Look", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InvChip("Portrait", !current.landscape) { current = current.copy(landscape = false); scopeLabel = "Custom" }
                InvChip("Landscape", current.landscape) { current = current.copy(landscape = true); scopeLabel = "Custom" }
                InvChip(if (current.compare) "Compare: on" else "Compare: off", current.compare) { current = current.copy(compare = !current.compare); scopeLabel = "Custom" }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InvHeaderPill("Save as my scope") { showSaveName = true }
                InvHeaderPill("Make this my default") {
                    val name = if (scopeLabel == "Custom") "My default" else scopeLabel
                    val named = current.copy(name = name)
                    val others = prefs.saved.filter { it.name != name }
                    val isPreset = ReportPresets.all.any { it.name == name }
                    savePrefs(prefs.copy(defaultName = name, saved = if (isPreset) prefs.saved else others + named), "Default set")
                    scopeLabel = name
                    current = named
                }
            }
            if (prefs.saved.any { it.name == scopeLabel }) {
                Row(Modifier.clickable {
                    val name = scopeLabel
                    savePrefs(prefs.copy(defaultName = if (prefs.defaultName == name) "" else prefs.defaultName, saved = prefs.saved.filter { it.name != name }), "Scope removed")
                    current = ReportPresets.all.first(); scopeLabel = current.name
                }) { Text("Delete this saved scope", color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
            }

            message?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }

            Box(
                Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(12.dp))
                    .background(c.accentText).clickable { generate() }.padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Make the report", color = c.background, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Text("Needs an internet connection. Costs and profit only appear if your account may see them.", color = c.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(navBottom + 16.dp))
        }
    }

    if (showPicker) {
        DatePickerDialogBox(
            today = today,
            onType = { showPicker = false; showCustom = true },
            onDismiss = { showPicker = false },
            onPicked = { from, to -> customFrom = from; customTo = to; kind = PeriodKind.CUSTOM; showPicker = false },
        )
    }

    if (showCustom) {
        var fromText by remember { mutableStateOf((customFrom ?: today.minusDays(29)).format(builderDayInput)) }
        var toText by remember { mutableStateOf((customTo ?: today).format(builderDayInput)) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text("Choose dates", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormTextField(
                        value = fromText,
                        onValueChange = { fromText = it.filter { ch -> ch.isDigit() || ch == '/' } },
                        label = "From (DD/MM/YYYY)",
                        keyboardType = KeyboardType.Number,
                    )
                    FormTextField(
                        value = toText,
                        onValueChange = { toText = it.filter { ch -> ch.isDigit() || ch == '/' } },
                        label = "To (DD/MM/YYYY)",
                        keyboardType = KeyboardType.Number,
                    )
                    Text("Up to 93 days at a time.", color = c.textSecondary, fontSize = 12.sp)
                    error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val from = parseDay(fromText)
                    val to = parseDay(toText)
                    when {
                        from == null || to == null -> error = "Type both dates like 01/11/2026."
                        from.isAfter(to) -> error = "The first date must not be after the second."
                        to.isAfter(today) -> error = "The last date cannot be in the future."
                        ChronoUnit.DAYS.between(from, to) >= MAX_DAYS -> error = "Choose at most 93 days."
                        else -> { customFrom = from; customTo = to; kind = PeriodKind.CUSTOM; showCustom = false }
                    }
                }) { Text("Use these dates", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showCustom = false }) { Text("Cancel") } },
        )
    }

    if (showSaveName) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveName = false },
            title = { Text("Name this scope", fontWeight = FontWeight.Bold) },
            text = {
                FormTextField(value = name, onValueChange = { name = it.take(30) }, label = "For example: Monthly meeting")
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isNotEmpty() && ReportPresets.all.none { it.name.equals(n, ignoreCase = true) }) {
                        val named = current.copy(name = n)
                        savePrefs(prefs.copy(saved = prefs.saved.filter { it.name != n } + named), "Scope saved")
                        current = named
                        scopeLabel = n
                        showSaveName = false
                    }
                }) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showSaveName = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, color = SamilliTheme.colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Stepper(label: String, onClick: () -> Unit) {
    val c = SamilliTheme.colors
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, c.cardBorder, RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}

/** Draws the PDF pages as pictures, at most 12, about 900 pixels wide. Returns the pictures and the real page count. */
private fun renderPages(file: File): Pair<List<Bitmap>, Int> {
    val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = PdfRenderer(fd)
    try {
        val total = renderer.pageCount
        val out = ArrayList<Bitmap>()
        for (i in 0 until minOf(total, 12)) {
            val p = renderer.openPage(i)
            val w = 900
            val h = (w.toFloat() * p.height / p.width).toInt()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(AColor.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            p.close()
            out.add(bmp)
        }
        return out to total
    } finally {
        renderer.close()
        fd.close()
    }
}

/** A calendar to pick the first and last day. Typing the dates is still possible. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerDialogBox(
    today: LocalDate,
    onType: () -> Unit,
    onDismiss: () -> Unit,
    onPicked: (LocalDate, LocalDate) -> Unit,
) {
    val c = SamilliTheme.colors
    val state = rememberDateRangePickerState()
    var error by remember { mutableStateOf<String?>(null) }
    fun day(ms: Long?): LocalDate? = ms?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = c.background) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                DateRangePicker(
                    state = state,
                    modifier = Modifier.weight(1f, fill = false).height(480.dp),
                    title = { Text("Pick the first and last day", modifier = Modifier.padding(start = 24.dp, top = 16.dp), fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                )
                error?.let { Text(it, color = c.urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 24.dp)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onType) { Text("Type dates") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = {
                        val from = day(state.selectedStartDateMillis)
                        val to = day(state.selectedEndDateMillis) ?: from
                        when {
                            from == null || to == null -> error = "Tap a first day, then a last day."
                            to.isAfter(today) -> error = "The last day cannot be in the future."
                            ChronoUnit.DAYS.between(from, to) >= MAX_DAYS -> error = "Choose at most 93 days."
                            else -> onPicked(from, to)
                        }
                    }) { Text("Use these dates", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
