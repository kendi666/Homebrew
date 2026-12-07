package com.brewmaster.presentation.screen.bean

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.roast.EZ_GRINDERS
import com.brewmaster.presentation.screen.brew.BeanBrewStart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EzBrewScreen(
    onNavigateBack: () -> Unit,
    onReady: (BeanBrewStart) -> Unit,
    viewModel: EzBrewViewModel = hiltViewModel()
) {
    val vm = viewModel
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) vm.onPhotoPicked(uri)
    }

    // The system back gesture walks the wizard back too, instead of leaving it.
    BackHandler(enabled = vm.step > 1) { vm.back(onNavigateBack) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Ez Brew  ${vm.step}/5", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { vm.back(onNavigateBack) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (vm.step) {
                1 -> PhotoStep(vm) { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                2 -> BrewChoiceStep(vm)
                3 -> GrindStep(vm)
                4 -> MethodStep(vm)
                else -> ReadyStep(vm, onNavigateBack, onReady)
            }
        }
    }
}

@Composable
private fun PhotoStep(vm: EzBrewViewModel, onPick: () -> Unit) {
    Text("Photo of the beans", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(
        "Color and surface only. Printed roast names are ignored.",
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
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
}

@Composable
private fun BrewChoiceStep(vm: EzBrewViewModel) {
    Text("How do you want to brew?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    when {
        vm.readingRoast -> {
            Text("Reading the roast from the photo…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            CircularProgressIndicator()
        }
        vm.roastFromPhoto && vm.readsLight ->
            Text("This roast reads light. Manual is recommended.", color = MaterialTheme.colorScheme.primary)
        vm.roastFromPhoto ->
            Text("The photo reads as ${vm.roast.label}. Change it below if it looks wrong.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        vm.roastFailure.isNotBlank() ->
            Text(
                "Using the on-device suggestion. ${vm.roastFailure} Choose a roast class.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        else ->
            Text("Choose a roast class.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!vm.readingRoast) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoastClass.entries.forEach { option ->
                FilterChip(
                    selected = vm.roast == option,
                    onClick = { vm.chooseRoast(option) },
                    label = { Text(option.label) }
                )
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = vm.manual, onClick = { vm.chooseManual(true) }, label = { Text("Manual") })
        FilterChip(selected = !vm.manual, onClick = { vm.chooseManual(false) }, label = { Text("Espresso") })
    }
    if (!vm.manual) {
        Text(
            "Espresso gives a grind and temperature. The brew screen runs manual methods only.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    NextButton(enabled = !vm.busy, label = "Next") { vm.nextFromBrewChoice() }
}

@Composable
private fun GrindStep(vm: EzBrewViewModel) {
    val grinderName = vm.grinder?.label.orEmpty()
    Text("Grind size", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(
        "Choose a grinder. Timemore Sculptor 078 is about 25 µm of burr travel per step.",
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    EZ_GRINDERS.forEach { option ->
        FilterChip(
            selected = vm.grinder == option,
            onClick = { vm.chooseGrinder(option) },
            label = { Text(option.label) },
            modifier = Modifier.fillMaxWidth()
        )
    }
    if (vm.loadingGrind) {
        Text("Getting a grind for $grinderName…")
        CircularProgressIndicator()
    }
    vm.advice?.let { show ->
        if (show.fromDevice) {
            Text(
                "Using the on-device suggestion. ${vm.adviceFailure}",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "Grind for $grinderName: ${show.grindSetting}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
    NextButton(enabled = vm.advice != null && !vm.loadingGrind, label = "Next") { vm.nextFromGrind() }
}

@Composable
private fun MethodStep(vm: EzBrewViewModel) {
    val show = vm.advice
    Text("Method and temperature", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (show == null) {
        Text("Go back and get a grind setting first.")
        return
    }
    if (show.fromDevice) {
        Text(
            "Using the on-device suggestion. ${vm.adviceFailure}",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(show.methodName, fontWeight = FontWeight.SemiBold)
            Text("${show.tempMin}–${show.tempMax}°C")
            Text("Grind: ${show.grindSetting}")
        }
    }
    NextButton(enabled = true, label = "Next") { vm.nextFromMethod() }
}

@Composable
private fun ReadyStep(
    vm: EzBrewViewModel,
    onNavigateBack: () -> Unit,
    onReady: (BeanBrewStart) -> Unit
) {
    val show = vm.advice
    if (show == null) {
        Text("Go back and get a grind setting first.")
        return
    }
    if (show.espresso) {
        Text("Your espresso starting point", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("${vm.grinder?.label.orEmpty()} · ${show.grindSetting} · ${show.tempMin}–${show.tempMax}°C")
        Text(
            "The brew screen runs manual methods only, so espresso ends here. Dial in from this grind by taste.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onNavigateBack, modifier = Modifier.fillMaxWidth()) {
            Text("Done", fontWeight = FontWeight.Bold)
        }
        return
    }
    Text("Ready to Brew?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(
        "Opens the brew screen with these choices. You can still change them.",
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text("${show.methodName} · ${show.tempMin}–${show.tempMax}°C · ${show.grindSetting}")
    if (vm.grinder?.dashboardId == null) {
        Text(
            "${vm.grinder?.label.orEmpty()} is not on the brew screen's dial wheel. Set ${show.grindSetting} on the grinder yourself.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Button(
        onClick = { vm.startPlan()?.let(onReady) },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Text("Ready to Brew?", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NextButton(enabled: Boolean, label: String, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
