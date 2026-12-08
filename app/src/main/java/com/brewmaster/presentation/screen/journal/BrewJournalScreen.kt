package com.brewmaster.presentation.screen.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.brewmaster.data.GearStore
import com.brewmaster.domain.coach.BrewResult
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.roast.EZ_GRINDERS
import com.brewmaster.domain.roast.GrindBridge
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.model.GrindSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrewJournalScreen(
    onNavigateBack: () -> Unit,
    viewModel: BrewJournalViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Brew Journal",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::openAddDialog,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Log a brew",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.logs.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "📓", style = MaterialTheme.typography.displayLarge)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No brews logged yet",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tap + to record one",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.averageRating?.let { avg ->
                        item {
                            Text(
                                text = "${state.logs.size} brews · avg ${"%.1f".format(avg)}★",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                    items(state.logs, key = { it.id }) { log ->
                        BrewLogCard(
                            log = log,
                            techniqueLabel = state.techniqueNames[log.techniqueId] ?: log.techniqueId,
                            onDelete = { viewModel.requestDeleteLog(log) },
                            onResult = { viewModel.openResult(log) },
                            onAdvice = { viewModel.askNextBrew(log) },
                            adviceLoading = log.id in state.adviceLoading,
                            fallbackReason = state.adviceFallbackReason[log.id]
                        )
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (state.showAddDialog) {
        AddBrewLogDialog(
            techniques = state.techniques.map { it.id to it.name },
            onDismiss = viewModel::dismissAddDialog,
            onSave = viewModel::saveLog
        )
    }

    state.resultFor?.let { target ->
        BrewResultDialog(
            log = target,
            onDismiss = viewModel::dismissResult,
            onSave = viewModel::saveResult
        )
    }

    state.logPendingDeletion?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteLog,
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(text = "Delete this log?") },
            text = { Text(text = "\"${pending.beanName}\" will be removed from your journal.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteLog) {
                    Text(text = "Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeleteLog) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

@Composable
private fun BrewLogCard(
    log: BrewLog,
    techniqueLabel: String,
    onDelete: () -> Unit,
    onResult: () -> Unit,
    onAdvice: () -> Unit,
    adviceLoading: Boolean,
    fallbackReason: String?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = log.beanName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StarRow(rating = log.rating)
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete log",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$techniqueLabel · ${log.coffeeWeight}g · 1:${formatRatio(log.ratio)} · ${log.grindSize.label}" +
                    (if (log.isIce) " · Iced" else "") +
                    log.dripper?.let { " · $it" }.orEmpty() +
                    log.grinderSetting?.let { dial -> " · ${log.grinderName?.let { "$it " }.orEmpty()}$dial" }.orEmpty() +
                    log.brewTimeSec?.let { sec -> " · %d:%02d".format(sec / 60, sec % 60) }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formatDate(log.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!log.notes.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ResultSection(log, onResult, onAdvice, adviceLoading, fallbackReason)
        }
    }
}

/** Refractometer result, the verdict, and the one change suggested for the next brew. */
@Composable
private fun ResultSection(
    log: BrewLog,
    onResult: () -> Unit,
    onAdvice: () -> Unit,
    adviceLoading: Boolean,
    fallbackReason: String?
) {
    val ext = log.extractionPercent
    val tds = log.tds
    if (ext != null && tds != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "TDS ${String.format(Locale.US, "%.2f", tds)} % · EXT ${BrewResult.one(ext)} % · cup ${BrewResult.one(log.beverageWeight ?: 0.0)} g",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        BrewResult.verdict(log)?.let { verdict ->
            val inBox = ext in BrewResult.EXT_MIN..BrewResult.EXT_MAX && tds in BrewResult.TDS_MIN..BrewResult.TDS_MAX
            Text(
                text = verdict,
                style = MaterialTheme.typography.labelMedium,
                color = if (inBox) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
    log.nextBrewAdvice?.takeIf { it.isNotBlank() }?.let { advice ->
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "Next brew",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = advice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (fallbackReason != null && advice.startsWith("On-device")) {
                    Text(
                        text = fallbackReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onResult) {
            Text(if (tds == null) "Add TDS result" else "Edit result")
        }
        if (ext != null) {
            if (adviceLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Asking…", style = MaterialTheme.typography.labelMedium)
            } else {
                TextButton(onClick = onAdvice) {
                    Text(if (log.nextBrewAdvice.isNullOrBlank()) "Next brew advice" else "Ask again")
                }
            }
        }
    }
}

/**
 * Enter the refractometer reading and the weighed cup. Grinder, setting, time and
 * temperature are prefilled from the log and can be corrected (a grinder that is
 * not on the brew screen's wheel, such as Sculptor 078, is typed here).
 */
@Composable
private fun BrewResultDialog(
    log: BrewLog,
    onDismiss: () -> Unit,
    onSave: (
        log: BrewLog,
        tds: Double,
        beverageWeight: Double,
        tempUsed: Int?,
        grinderName: String?,
        grinderSetting: String?,
        brewTimeSec: Int?,
        notes: String?,
        dripper: String?
    ) -> Unit
) {
    val estimate = BrewResult.estimatedBeverage(log)
    val context = LocalContext.current
    // My gear first; the whole catalogue when none is set. A saved name not in the list is kept.
    val dripperOptions = remember {
        GearStore.drippers(context).ifEmpty { Drippers.ALL }.map { it.name }
            .let { names -> if (log.dripper != null && log.dripper !in names) names + log.dripper else names }
    }
    var dripperText by remember(log.id) { mutableStateOf(log.dripper.orEmpty()) }
    var tdsText by remember(log.id) { mutableStateOf(log.tds?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()) }
    var cupText by remember(log.id) { mutableStateOf(log.beverageWeight?.let { BrewResult.one(it) }.orEmpty()) }
    var tempText by remember(log.id) { mutableStateOf(log.tempUsed?.toString().orEmpty()) }
    var grinderText by remember(log.id) { mutableStateOf(log.grinderName.orEmpty()) }
    var settingText by remember(log.id) { mutableStateOf(log.grinderSetting.orEmpty()) }
    var timeText by remember(log.id) {
        mutableStateOf(log.brewTimeSec?.let { String.format(Locale.US, "%d:%02d", it / 60, it % 60) }.orEmpty())
    }
    var notesText by remember(log.id) { mutableStateOf(log.notes.orEmpty()) }

    val tds = parseDecimal(tdsText)?.takeIf { it in 0.3..20.0 }
    val cup = parseDecimal(cupText)?.takeIf { it > 0.0 && it <= log.waterWeight + 1000.0 }
    val ext = if (tds != null && cup != null && log.coffeeWeight > 0) tds * cup / log.coffeeWeight else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Brew result") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "${BrewResult.one(log.coffeeWeight)} g coffee · ${log.waterWeight.toInt()} g water",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tdsText,
                        onValueChange = { tdsText = it },
                        label = { Text("TDS %") },
                        singleLine = true,
                        isError = tdsText.isNotBlank() && tds == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cupText,
                        onValueChange = { cupText = it },
                        label = { Text("Cup (g)") },
                        singleLine = true,
                        isError = cupText.isNotBlank() && cup == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Weigh the drink, not the water poured" +
                        (if (log.isIce) ", ice included" else "") +
                        ". Not weighed? About ${estimate.toInt()} g.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (cupText.isBlank()) {
                    TextButton(onClick = { cupText = BrewResult.one(estimate) }) {
                        Text("Use the estimate")
                    }
                }
                // A cup this close to the water poured is almost always the water, not the drink:
                // the bed keeps about 2 g per g of coffee, and the extraction would read too high.
                if (cup != null && log.coffeeWeight > 0 && cup > log.waterWeight - log.coffeeWeight) {
                    Text(
                        text = "That is close to the ${log.waterWeight.toInt()} g of water poured. The cup is usually " +
                            "about ${estimate.toInt()} g, because the coffee bed keeps water. Weigh the drink, " +
                            "or extraction will read too high.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { cupText = BrewResult.one(estimate) }) {
                        Text("Use about ${estimate.toInt()} g")
                    }
                }
                ext?.let { value ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Extraction ${BrewResult.one(value)} %",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Time m:ss") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tempText,
                        onValueChange = { tempText = it },
                        label = { Text("Kettle °C") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                FieldLabel("Dripper")
                ChipFlowRow(
                    options = dripperOptions.map { it to it },
                    selectedKey = dripperText,
                    onSelect = { dripperText = if (dripperText == it) "" else it }
                )
                Spacer(Modifier.height(10.dp))
                FieldLabel("Grinder")
                val chosen = GrindBridge.optionFor(grinderText)?.label
                ChipFlowRow(
                    options = EZ_GRINDERS.map { it.label to it.label },
                    selectedKey = chosen.orEmpty(),
                    onSelect = { grinderText = it }
                )
                if (chosen == null) {
                    OutlinedTextField(
                        value = grinderText,
                        onValueChange = { grinderText = it },
                        label = { Text("Other grinder") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = settingText,
                    onValueChange = { settingText = it },
                    label = { Text("Grinder setting") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                GrindBridge.scaleHint(grinderText)?.let { scale ->
                    Text(
                        text = scale,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Taste (e.g. bitter finish)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = tds != null && cup != null,
                onClick = {
                    if (tds != null && cup != null) {
                        onSave(
                            log,
                            tds,
                            cup,
                            tempText.trim().toIntOrNull()?.takeIf { it in 60..100 } ?: log.tempUsed,
                            grinderText,
                            settingText,
                            parseTime(timeText) ?: log.brewTimeSec,
                            notesText,
                            dripperText
                        )
                    }
                }
            ) {
                Text(text = "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "Cancel") }
        }
    )
}

private fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** "3:30" or "210" (seconds) → 210. */
private fun parseTime(text: String): Int? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(':', '.')
    val total = if (parts.size == 2) {
        val minutes = parts[0].toIntOrNull() ?: return null
        val seconds = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        minutes * 60 + seconds
    } else {
        trimmed.toIntOrNull()
    }
    return total?.takeIf { it in 1..3600 }
}

@Composable
private fun StarRow(rating: Int, onRate: ((Int) -> Unit)? = null) {
    Row {
        for (i in 1..5) {
            Icon(
                imageVector = if (i <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(if (onRate != null) 32.dp else 18.dp)
                    .then(
                        if (onRate != null) Modifier.clickable { onRate(i) } else Modifier
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBrewLogDialog(
    techniques: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSave: (
        beanName: String,
        techniqueId: String,
        grindSize: GrindSize,
        ratio: Double,
        coffeeWeight: Double,
        isIce: Boolean,
        rating: Int,
        notes: String?
    ) -> Unit
) {
    var beanName by remember { mutableStateOf("") }
    var techniqueId by remember { mutableStateOf(techniques.firstOrNull()?.first ?: "single_cup") }
    var grind by remember { mutableStateOf(GrindSize.MEDIUM_FINE) }
    var ratioText by remember { mutableStateOf("16.67") }
    var weightText by remember { mutableStateOf("15") }
    var isIce by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(4) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "Log a brew") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = beanName,
                    onValueChange = { beanName = it },
                    label = { Text("Bean / coffee name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))

                FieldLabel("Technique")
                ChipFlowRow(
                    options = techniques.map { it.first to it.second },
                    selectedKey = techniqueId,
                    onSelect = { techniqueId = it }
                )
                Spacer(Modifier.height(10.dp))

                FieldLabel("Grind")
                ChipFlowRow(
                    options = GrindSize.entries.map { it.name to it.label },
                    selectedKey = grind.name,
                    onSelect = { grind = GrindSize.valueOf(it) }
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text("Coffee (g)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ratioText,
                        onValueChange = { ratioText = it },
                        label = { Text("Ratio 1:") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    FieldLabel("Iced")
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.material3.Switch(
                        checked = isIce,
                        onCheckedChange = { isIce = it }
                    )
                }
                Spacer(Modifier.height(6.dp))

                FieldLabel("Rating")
                StarRow(rating = rating, onRate = { rating = it })
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Tasting notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ratio = ratioText.replace(',', '.').toDoubleOrNull() ?: 16.67
                val weight = weightText.replace(',', '.').toDoubleOrNull() ?: 15.0
                onSave(beanName, techniqueId, grind, ratio, weight, isIce, rating, notes)
            }) {
                Text(text = "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "Cancel") }
        }
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
}

/** Simple wrapping row of selectable chips. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipFlowRow(
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        options.forEach { (key, label) ->
            val selected = key == selectedKey
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { onSelect(key) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatRatio(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
