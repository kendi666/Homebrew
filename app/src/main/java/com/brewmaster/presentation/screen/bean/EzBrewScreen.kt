package com.brewmaster.presentation.screen.bean

import com.brewmaster.presentation.component.BrewChip
import com.brewmaster.presentation.component.tempRange
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.roast.BeanInfo
import com.brewmaster.domain.roast.EZ_GRINDERS
import com.brewmaster.domain.roast.EzBrewClient
import com.brewmaster.domain.roast.EzPlan
import com.brewmaster.domain.roast.EzTaste
import com.brewmaster.domain.gear.BrewStyle
import com.brewmaster.domain.gear.DripperType
import com.brewmaster.domain.roast.GrindBridge
import com.brewmaster.presentation.screen.brew.BeanBrewStart
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EzBrewScreen(
    onNavigateBack: () -> Unit,
    onReady: (BeanBrewStart) -> Unit,
    viewModel: EzBrewViewModel = hiltViewModel()
) {
    val vm = viewModel
    val beanPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) vm.onPhotoPicked(uri)
    }
    val labelPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) vm.onLabelPicked(uri)
    }
    val imageOnly = PickVisualMediaRequest(PickVisualMedia.ImageOnly)

    // The system back gesture walks the wizard back too, instead of leaving it.
    BackHandler(enabled = vm.step > 1) { vm.back(onNavigateBack) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Ez Brew  ${vm.step}/${EzBrewViewModel.STEPS}", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { vm.back(onNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        // One scroll position per step: a new step opens at its top, not where the last one was left.
        val scroll = key(vm.step) { rememberScrollState() }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (vm.step) {
                1 -> PhotoStep(vm) { beanPicker.launch(imageOnly) }
                2 -> BeanStep(vm) { labelPicker.launch(imageOnly) }
                3 -> BrewChoiceStep(vm)
                4 -> GrindStep(vm)
                5 -> RecipeStep(vm)
                else -> ReadyStep(vm, onNavigateBack, onReady)
            }
        }
    }
}

// ---------------------------------------------------------------- 1. photo

@Composable
private fun PhotoStep(vm: EzBrewViewModel, onPick: () -> Unit) {
    Title("Photo of the beans")
    Hint("Color and surface only, for the roast. Printed roast names are ignored here; the bag comes next.")
    OutlinedButton(onClick = onPick) {
        Text(if (vm.photo == null) "Choose photo" else "Choose another photo")
    }
    vm.photo?.let {
        Card(shape = RoundedCornerShape(12.dp)) {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Beans",
                modifier = Modifier.fillMaxWidth().height(220.dp),
                contentScale = ContentScale.Crop
            )
        }
    }
    NextButton(enabled = vm.photo != null && !vm.busy, label = "Next") { vm.nextFromPhoto() }
    TextButton(onClick = { vm.skipPhoto() }, enabled = !vm.busy) { Text("Skip the photo") }
}

// ---------------------------------------------------------------- 2. bag info

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeanStep(vm: EzBrewViewModel, onScan: () -> Unit) {
    Title("About the beans")
    Hint("What the roaster says makes the recipe more precise: process, roast, tasting notes, roast date. Optional.")
    OutlinedButton(onClick = onScan, enabled = !vm.readingLabel) { Text("Scan the bag label") }
    if (vm.savedBeans.isNotEmpty()) {
        Text("Or a saved bean", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            vm.savedBeans.forEach { saved ->
                BrewChip(
                    selected = vm.bean.savedId == saved.id,
                    onClick = { vm.chooseSavedBean(saved) },
                    label = { Text(saved.name) }
                )
            }
        }
    }
    if (vm.readingLabel) {
        Text("Reading the label…")
        CircularProgressIndicator()
    }
    if (vm.labelFailure.isNotBlank()) {
        Text(vm.labelFailure, color = MaterialTheme.colorScheme.error)
    }
    if (!vm.readingLabel) {
        BeanFields(vm.bean) { change -> vm.editBean(change) }
        val preset = vm.preset
        if (!vm.bean.isEmpty) {
            Hint(
                preset?.let { "Process preset: ${it.processName} · ${tempRange(it.tempMin, it.tempMax, " °C")} · ${it.extractionNote}" }
                    ?: "No process preset matches; the recipe still uses the process text."
            )
            JournalSummary(vm)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!vm.bean.isEmpty) {
            OutlinedButton(onClick = { vm.clearBean() }) { Text("Clear") }
        }
        Button(
            onClick = { vm.nextFromBean() },
            enabled = !vm.readingLabel,
            modifier = Modifier.weight(1f)
        ) {
            Text(if (vm.bean.isEmpty) "Skip" else "Next", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BeanFields(bean: BeanInfo, onChange: ((BeanInfo) -> BeanInfo) -> Unit) {
    Field("Roaster", bean.roaster) { v -> onChange { it.copy(roaster = v) } }
    Field("Coffee name", bean.name) { v -> onChange { it.copy(name = v) } }
    Field("Origin", bean.origin) { v -> onChange { it.copy(origin = v) } }
    Field("Process", bean.process) { v -> onChange { it.copy(process = v, presetName = "") } }
    Field("Variety", bean.variety) { v -> onChange { it.copy(variety = v) } }
    Field("Roast on the bag (light, filter, omni…)", bean.roastLevel) { v -> onChange { it.copy(roastLevel = v) } }
    Field("Tasting notes", bean.tastingNotes, singleLine = false) { v -> onChange { it.copy(tastingNotes = v) } }
    RoastDateField(bean) { date -> onChange { it.copy(roastDate = date) } }
    Label("Roaster's brewing clue (optional)")
    Hint("From the bag or the roaster's card. The AI weighs it but may change it if the beans call for it.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Field("Temperature °C", bean.brewTemp, keyboard = KeyboardType.Number, modifier = Modifier.weight(1f)) { v ->
            onChange { it.copy(brewTemp = v) }
        }
        Field("Ratio 1:", bean.brewRatio, keyboard = KeyboardType.Decimal, modifier = Modifier.weight(1f)) { v ->
            onChange { it.copy(brewRatio = v) }
        }
    }
}

/** Roast date from a calendar, so it is always a real date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoastDateField(bean: BeanInfo, onDate: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = runCatching { LocalDate.parse(bean.roastDate.trim()) }.getOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { open = true }) {
            Text(current?.let { "Roast date: $it" } ?: "Set roast date")
        }
        if (current != null) TextButton(onClick = { onDate("") }) { Text("Clear") }
    }
    bean.daysSinceRoast()?.let { Hint("Roasted $it days ago.") }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (current ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onValue: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier
    )
}

// ---------------------------------------------------------------- 3. roast, brew, taste

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrewChoiceStep(vm: EzBrewViewModel) {
    Title("Roast, brew and taste")
    val bag = vm.roastFromBag()
    when {
        vm.readingRoast -> {
            Hint("Reading the roast from the photo…")
            CircularProgressIndicator()
        }
        vm.photoRoast != null && bag != null && vm.photoRoast != bag ->
            Text(
                "The photo reads ${vm.photoRoast?.label}, the bag says ${bag.label}. Pick the one you trust.",
                color = MaterialTheme.colorScheme.error
            )
        vm.roastFromPhoto && vm.readsLight ->
            Text("This roast reads light. Manual is recommended.", color = MaterialTheme.colorScheme.primary)
        vm.roastFromPhoto -> Hint("The photo reads as ${vm.roast.label}. Change it below if it looks wrong.")
        bag != null -> Hint("From the bag: ${bag.label}.")
        vm.roastFailure.isNotBlank() -> Hint("The photo was not read. ${vm.roastFailure} Choose a roast class.")
        else -> Hint("Choose a roast class.")
    }
    if (!vm.readingRoast) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoastClass.entries.forEach { option ->
                BrewChip(selected = vm.roast == option, onClick = { vm.chooseRoast(option) }, label = { Text(option.label) })
            }
        }
    }

    Label("Brew")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BrewChip(selected = vm.manual, onClick = { vm.chooseManual(true) }, label = { Text("Manual") })
        BrewChip(selected = !vm.manual, onClick = { vm.chooseManual(false) }, label = { Text("Espresso") })
    }

    Label("Dose")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "−",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.clickable { vm.changeDose(-0.5) }.padding(horizontal = 18.dp, vertical = 4.dp)
        )
        Text("${grams(vm.dose)} g", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "+",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.clickable { vm.changeDose(0.5) }.padding(horizontal = 18.dp, vertical = 4.dp)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(12.0, 15.0, 18.0, 20.0).forEach { preset ->
            BrewChip(selected = vm.dose == preset, onClick = { vm.chooseDose(preset) }, label = { Text("${grams(preset)} g") })
        }
    }
    vm.dripper?.takeIf { vm.manual }?.let { dripper ->
        dripper.doseWarning(vm.dose)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            ?: dripper.doseText?.let { Hint("${dripper.name} is made for $it.") }
    }
    if (!vm.manual) Hint("Espresso gives a grind, ratio and temperature. The brew screen runs manual methods only.")

    if (vm.manual) {
        Label("Dripper")
        if (!vm.hasGear) Hint("Tip: tick the drippers you own in Settings → My gear, and only those show here.")
        DripperType.entries.forEach { type ->
            val ofType = vm.drippers.filter { it.type == type }
            if (ofType.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ofType.forEach { option ->
                        BrewChip(selected = vm.dripper == option, onClick = { vm.chooseDripper(option) }, label = { Text(option.name) })
                    }
                }
            }
        }
        Hint(
            vm.dripper?.let { "${it.type.label} · ${it.flow.label.lowercase(Locale.US)} flow. Only methods it can brew are suggested." }
                ?: "No dripper chosen: any method may be suggested."
        )

        // Percolation or immersion first; the AI then picks a method of that style only.
        Label("Brew style")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.styles.forEach { option ->
                BrewChip(selected = vm.style == option, onClick = { vm.chooseStyle(option) }, label = { Text(option.label) })
            }
        }
        Hint(
            if (vm.styles.size == 1) "${vm.dripper?.name ?: "This dripper"} brews ${vm.style.label.lowercase(Locale.US)} only."
            else when (vm.style) {
                BrewStyle.PERCOLATION -> "Water flows through the bed the whole time (pour-over methods)."
                BrewStyle.IMMERSION -> "The coffee steeps with the outlet closed, then drains (Switch-style methods)."
            }
        )
    }

    Label("Water")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        vm.waterOptions.forEach { option ->
            BrewChip(
                selected = vm.water == option,
                onClick = { vm.chooseWater(option) },
                label = { Text("${option.name} · ${option.ppmText}") }
            )
        }
    }
    Hint(
        vm.water?.let { "Its minerals go to the AI: they shift temperature, grind and ratio. Set your usual water in Settings → My gear." }
            ?: "No water chosen. Set your usual water in Settings → My gear."
    )

    Label("Water temperature")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BrewChip(selected = !vm.tempFixed, onClick = { vm.chooseTempFixed(false) }, label = { Text("AI decides") })
        BrewChip(selected = vm.tempFixed, onClick = { vm.chooseTempFixed(true) }, label = { Text("I set it") })
    }
    if (vm.tempFixed) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "−",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.clickable { vm.changeTemp(-1) }.padding(horizontal = 18.dp, vertical = 4.dp)
            )
            Text("${vm.fixedTemp} °C", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "+",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.clickable { vm.changeTemp(1) }.padding(horizontal = 18.dp, vertical = 4.dp)
            )
        }
    }
    vm.bean.clueText()?.let { clue ->
        Hint("Roaster's clue: $clue. The AI weighs it as a hint" + if (vm.tempFixed) "; your temperature is fixed." else ".")
    }
    if (vm.tempFixed) Hint("The recipe is built around this temperature: grind, ratio and pours adjust to it.")

    Label("Taste target")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EzTaste.entries.forEach { option ->
            BrewChip(selected = vm.taste == option, onClick = { vm.chooseTaste(option) }, label = { Text(option.label) })
        }
    }
    Hint(vm.taste.description)
    NextButton(enabled = !vm.busy, label = "Get the recipe") { vm.nextFromBrewChoice() }
}

// ---------------------------------------------------------------- 4. grinder

@Composable
private fun GrindStep(vm: EzBrewViewModel) {
    Title("Grind")
    val plan = vm.plan
    when {
        vm.loadingPlan -> {
            Hint("Working out the recipe for these beans…")
            CircularProgressIndicator()
        }
        plan != null && plan.fromDevice -> {
            Hint("Using the on-device recipe. ${vm.planFailure}")
            TextButton(onClick = { vm.retryPlan() }) { Text("Ask OpenAI again") }
        }
    }
    Hint("Pick your grinder. The grind is worked out once for these beans and converted, so every grinder gets the same grind.")
    EZ_GRINDERS.forEach { option ->
        BrewChip(
            selected = vm.grinder == option,
            onClick = { vm.chooseGrinder(option) },
            label = { Text(option.label) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    val grind = vm.grind
    if (plan != null && grind != null) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${vm.grinder?.label}: ${grind.display}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Hint("${grind.grindSize.label} · same as ${clicks(plan.c40Clicks)} clicks on a ${GrindBridge.REFERENCE}")
                grind.note?.let { Hint(it) }
            }
        }
    }
    NextButton(enabled = plan != null && vm.grinder != null && !vm.loadingPlan, label = "Next") { vm.nextFromGrind() }
}

// ---------------------------------------------------------------- 5. recipe

@Composable
private fun RecipeStep(vm: EzBrewViewModel) {
    val plan = vm.plan
    val grind = vm.grind
    Title("Recipe")
    if (vm.loadingPlan) {
        Hint("Refitting the recipe for ${EzBrewClient.methodName(vm.chosenMethod) ?: "the AI's choice"}…")
        CircularProgressIndicator()
        MethodPicker(vm)
        return
    }
    if (plan == null || grind == null) {
        Text("Go back and pick a grinder first.")
        return
    }
    if (plan.fromDevice) Hint("Using the on-device recipe. ${vm.planFailure}")
    if (plan.fromJournal) Hint("Your reference brew from the journal, repeated as it was.")
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(plan.methodName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text("${tempRange(plan.tempMin, plan.tempMax, " °C")}")
            Text(ratioText(plan.ratio, plan.espresso, vm.dose))
            Text("Grind: ${grind.display} on ${vm.grinder?.label}")
            if (!plan.espresso) vm.dripper?.let { Text("Dripper: ${it.name} · ${vm.style.label.lowercase(Locale.US)}") }
            vm.water?.let { Text("Water: ${it.name} · ${it.ppmText}") }
            Text("Taste target: ${plan.taste.label}")
            if (vm.tempFixed) Hint("Temperature set by you.")
            vm.bean.clueText()?.let { Hint("Roaster suggested: $it") }
        }
    }
    if (plan.why.isNotBlank()) {
        Label("Why")
        Hint(plan.why)
    }
    if (plan.tip.isNotBlank()) {
        Label("Tip")
        Hint(plan.tip)
    }
    if (!plan.espresso) {
        MethodPicker(vm)
        MethodComparison(vm, plan)
    }
    NextButton(enabled = true, label = "Next") { vm.nextFromRecipe() }
}

/** What the journal already knows about these beans: the AI starts from it. */
@Composable
private fun JournalSummary(vm: EzBrewViewModel) {
    val history = vm.beanHistory
    if (history.isEmpty()) return
    val reference = vm.reference
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Journal: ${history.size} brew${if (history.size == 1) "" else "s"} of these beans", fontWeight = FontWeight.SemiBold)
            if (reference != null) {
                Text(
                    "✅ Reference: ${vm.techniqueName(reference.techniqueId)} · " +
                        listOfNotNull(
                            reference.grinderSetting?.let { "${reference.grinderName ?: "grinder"} $it" },
                            reference.tempUsed?.let { "$it °C" },
                            "1:${clicks(reference.ratio)}"
                        ).joinToString(" · ") + " · ★${reference.rating}"
                )
                Hint("The AI starts from this brew, and the recipe step can repeat it as it was.")
            } else {
                val last = history.first()
                Hint(
                    "Last: ${vm.techniqueName(last.techniqueId)} · ★${last.rating}" +
                        (last.notes?.lineSequence()?.firstOrNull()?.let { " · $it" } ?: "") +
                        ". No balanced brew yet; the AI is told what to move away from."
                )
            }
        }
    }
}

/** Brew with another method: the AI refits grind, ratio and temperature to it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MethodPicker(vm: EzBrewViewModel) {
    if (!vm.manual) return
    val options = vm.methodOptions
    if (options.isEmpty()) return
    Label("Prefer another method?")
    Hint("Each method has its own pour pattern and usual ratio (some run short, 1:14–1:15; others long, 1:16–1:18). Pick one and the AI refits the grind, ratio and temperature to it.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BrewChip(
            selected = vm.chosenMethod == null && !vm.usingReference,
            onClick = { vm.chooseMethod(null) },
            label = { Text("AI's pick") }
        )
        if (vm.referencePlan != null) {
            BrewChip(
                selected = vm.usingReference,
                onClick = { vm.useReference() },
                label = { Text("✅ My reference brew") }
            )
        }
        options.forEach { option ->
            BrewChip(
                selected = vm.chosenMethod == option.id,
                onClick = { vm.chooseMethod(option.id) },
                label = { Text("${option.name} · 1:${clicks(option.defaultRatio)}") }
            )
        }
    }
}

/** What the picked method changed against the AI's own choice, in the grinder's unit. */
@Composable
private fun MethodComparison(vm: EzBrewViewModel, plan: EzPlan) {
    val chosen = vm.chosenMethod ?: return
    val ai = vm.aiPick ?: return
    if (ai.methodId == chosen) {
        Hint("The AI would have picked this method too.")
        return
    }
    val option = vm.grinder ?: return
    val aiGrind = GrindBridge.convert(ai.c40Clicks, option, false).display
    val newGrind = GrindBridge.convert(plan.c40Clicks, option, false).display
    val lines = mutableListOf<String>()
    if (aiGrind != newGrind) lines += "grind $aiGrind → $newGrind"
    if (ai.ratio != plan.ratio) lines += "ratio 1:${clicks(ai.ratio)} → 1:${clicks(plan.ratio)}"
    if (ai.tempMin != plan.tempMin || ai.tempMax != plan.tempMax) {
        lines += "${ai.tempMin}–${ai.tempMax} → ${tempRange(plan.tempMin, plan.tempMax, " °C")}"
    }
    Label("Compared with the AI's pick (${ai.methodName})")
    Hint(if (lines.isEmpty()) "Same grind, ratio and temperature." else lines.joinToString(" · "))
}

// ---------------------------------------------------------------- 6. ready

@Composable
private fun ReadyStep(
    vm: EzBrewViewModel,
    onNavigateBack: () -> Unit,
    onReady: (BeanBrewStart) -> Unit
) {
    val plan = vm.plan
    val grind = vm.grind
    if (plan == null || grind == null) {
        Text("Go back and pick a grinder first.")
        return
    }
    val beanName = vm.bean.displayName
    if (plan.espresso) {
        Title("Your espresso starting point")
        if (beanName.isNotBlank()) Text(beanName, fontWeight = FontWeight.SemiBold)
        Text("${vm.grinder?.label.orEmpty()} · ${grind.display} · ${tempRange(plan.tempMin, plan.tempMax, " °C")} · ${ratioText(plan.ratio, true, vm.dose)}")
        Hint("The brew screen runs manual methods only, so espresso ends here. Dial in from this grind by taste.")
        Button(onClick = onNavigateBack, modifier = Modifier.fillMaxWidth()) { Text("Done", fontWeight = FontWeight.Bold) }
        return
    }
    Title("Ready to Brew?")
    Hint("Opens the brew screen with these choices. You can still change them.")
    if (beanName.isNotBlank()) Text(beanName, fontWeight = FontWeight.SemiBold)
    Text("${plan.methodName} · ${tempRange(plan.tempMin, plan.tempMax, " °C")} · ${ratioText(plan.ratio, false, vm.dose)} · ${grind.display}")
    if (!vm.bean.isEmpty && vm.bean.savedId == null) Hint("The beans are saved to your bean list, so the journal can follow them.")
    if (grind.wheelLabel == null) {
        Hint("${vm.grinder?.label.orEmpty()} is set by hand: ${grind.display}. The journal records it.")
    }
    Button(
        onClick = { vm.ready(onReady) },
        enabled = !vm.saving,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Text(if (vm.saving) "Saving…" else "Ready to Brew?", fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- bits

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun NextButton(enabled: Boolean, label: String, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

private fun clicks(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)

/** "1:16 · 240 g water for 15 g" or "1:2.0 · 36 g out from 18 g". */
private fun ratioText(ratio: Double, espresso: Boolean, dose: Double): String {
    val r = String.format(Locale.US, "%.1f", ratio).removeSuffix(".0")
    return if (espresso) {
        "1:$r · ${(dose * ratio).roundToInt()} g out from ${grams(dose)} g"
    } else {
        "1:$r · ${(dose * ratio).roundToInt()} g water for ${grams(dose)} g"
    }
}

private fun grams(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString() else String.format(Locale.US, "%.1f", value)
