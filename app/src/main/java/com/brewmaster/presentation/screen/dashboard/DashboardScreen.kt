package com.brewmaster.presentation.screen.dashboard

import com.brewmaster.presentation.component.tempRange
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.brewmaster.domain.model.BrewCalculation
import com.brewmaster.domain.model.BrewMode
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.presentation.component.BrewModeToggle
import com.brewmaster.presentation.component.BrewSuggestionRow
import com.brewmaster.presentation.component.FilterDialPicker
import com.brewmaster.presentation.component.CoffeeBeanPickerCard
import com.brewmaster.presentation.component.CoffeeBeanPickerSheet
import com.brewmaster.presentation.component.GrindSizeSelector
import com.brewmaster.presentation.component.GrinderSelector
import com.brewmaster.presentation.component.ParameterCard
import com.brewmaster.presentation.component.StepPreviewList
import com.brewmaster.presentation.component.TargetProfileSelector
import com.brewmaster.presentation.component.TechniqueSelector
import com.brewmaster.presentation.component.CustomTechniqueEditor
import com.brewmaster.presentation.screen.brew.BrewSession
import com.brewmaster.presentation.screen.recipe.SaveRecipeDialog
import com.brewmaster.presentation.theme.DarkCard
import com.brewmaster.presentation.theme.IceBlue
import com.brewmaster.presentation.theme.LimeGreen
import com.brewmaster.presentation.theme.DarkSurfaceVariant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onStartBrewing: (BrewCalculation) -> Unit,
    onNavigateToRecipes: () -> Unit,
    onNavigateToCheatSheet: () -> Unit = {},
    onNavigateToJournal: () -> Unit = {},
    onNavigateToTroubleshoot: () -> Unit = {},
    onNavigateToGrindConvert: () -> Unit = {},
    onNavigateToEzBrew: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val incomingRecipe by BrewSession.pendingRecipe.collectAsState()
    val incomingBean by BrewSession.pendingBean.collectAsState()

    LaunchedEffect(incomingRecipe) {
        incomingRecipe?.let { recipe ->
            viewModel.loadRecipe(recipe)
            BrewSession.selectedRecipe = null
        }
    }
    LaunchedEffect(incomingBean) {
        incomingBean?.let { plan ->
            viewModel.applyBeanPlan(plan)
            BrewSession.selectedBeanPlan = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Room for the SAVE / START BREWING bar plus the gesture bar under it.
            .navigationBarsPadding()
            .padding(bottom = 150.dp)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Homebrew",
                style = MaterialTheme.typography.displayMedium,
                color = LimeGreen,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onNavigateToCheatSheet,
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceVariant
                ) {
                    Text(
                        text = "Cheat Sheet",
                        style = MaterialTheme.typography.labelMedium,
                        color = LimeGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Surface(
                    onClick = onNavigateToRecipes,
                    shape = RoundedCornerShape(12.dp),
                    color = DarkSurfaceVariant
                ) {
                    Text(
                        text = "Recipes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
        Text(
            text = "Craft your perfect cup",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 12.dp)
        )

        // --- Quick actions ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionChip(text = "Ez Brew", onClick = onNavigateToEzBrew)
            QuickActionChip(text = "Settings", onClick = onNavigateToSettings)
            QuickActionChip(text = "Brew Journal", onClick = onNavigateToJournal)
            QuickActionChip(text = "Troubleshoot", onClick = onNavigateToTroubleshoot)
            QuickActionChip(text = "Grind Convert", onClick = onNavigateToGrindConvert)
        }

        // --- Technique Selector ---
        SectionLabel("TECHNIQUE")
        Spacer(Modifier.height(8.dp))
        TechniqueSelector(
            techniques = state.techniques,
            selectedTechnique = state.selectedTechnique,
            onSelect = viewModel::onTechniqueSelected,
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedVisibility(
            visible = state.selectedTechnique?.id == "custom",
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CustomTechniqueEditor(
                tempMin = state.customTempMin,
                tempMax = state.customTempMax,
                steps = state.customSteps,
                onTempMinChanged = viewModel::onCustomTempMinChanged,
                onTempMaxChanged = viewModel::onCustomTempMaxChanged,
                onAddStep = viewModel::onAddCustomStep,
                onUpdateStep = viewModel::onUpdateCustomStep,
                onRemoveStep = viewModel::onRemoveCustomStep,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            )
        }

        state.customWarning?.let { warning ->
            if (state.selectedTechnique?.id == "custom") {
                Text(
                    text = warning,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // --- Target Profile ---
        Spacer(Modifier.height(24.dp))
        SectionLabel("TARGET PROFILE")
        Spacer(Modifier.height(8.dp))
        TargetProfileSelector(
            selected = state.targetProfile,
            onSelect = viewModel::onTargetProfileSelected,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        // --- Coffee Bean ---
        Spacer(Modifier.height(24.dp))
        SectionLabel("COFFEE BEAN")
        Spacer(Modifier.height(8.dp))
        CoffeeBeanPickerCard(
            selectedBean = state.selectedBean,
            onClick = viewModel::onBeanPickerOpen,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(24.dp))

        // --- Parameters ---
        SectionLabel("PARAMETERS")
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ParameterCard(
                label = "Coffee Weight",
                value = state.coffeeWeight,
                onValueChange = viewModel::onCoffeeWeightChanged,
                suffix = "g",
                modifier = Modifier.weight(1f)
            )
            ParameterCard(
                label = "Brew Ratio",
                value = state.ratio,
                onValueChange = viewModel::onRatioChanged,
                prefix = "1:",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))

        // --- Brew Mode ---
        SectionLabel("BREW MODE")
        Spacer(Modifier.height(8.dp))
        BrewModeToggle(
            mode = state.brewMode,
            onToggle = viewModel::onBrewModeToggled,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        AnimatedVisibility(
            visible = state.brewMode == BrewMode.ICE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            ParameterCard(
                label = "Ice Weight (default 40% of total)",
                value = state.iceWeight,
                onValueChange = viewModel::onIceWeightChanged,
                suffix = "g",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        // --- Grind Size ---
        SectionLabel("GRIND SIZE")
        Spacer(Modifier.height(8.dp))
        GrindSizeSelector(
            selected = state.grindSize,
            onSelect = viewModel::onGrindSizeChanged,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.otherGrinder != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Ez Brew grind: ${state.otherGrinder} · ${state.otherSetting.orEmpty()}. " +
                    "The journal records this. Moving the dial below replaces it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(12.dp))
        GrinderSelector(
            grinders = state.grinders,
            selectedGrinder = state.selectedGrinder,
            grindSize = state.grindSize,
            techniqueId = state.selectedTechnique?.id,
            onSelect = viewModel::onGrinderSelected,
            modifier = Modifier.fillMaxWidth()
        )

        state.selectedGrinder?.let { grinder ->
            Spacer(Modifier.height(12.dp))
            FilterDialPicker(
                grinder = grinder,
                selectedDial = state.grinderClicks.ifBlank {
                    grinder.filterDialLabels().getOrNull(grinder.filterDialLabels().size / 2).orEmpty()
                },
                onDialSelected = viewModel::onGrinderClicksChanged
            )
        }

        if (state.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            BrewSuggestionRow(
                suggestions = state.suggestions,
                selectedTechniqueId = state.selectedTechnique?.id,
                onSelect = viewModel::onSuggestionSelected
            )
        }

        Spacer(Modifier.height(28.dp))

        // --- Calculation Preview ---
        val calc = state.calculation
        if (calc != null) {
            SectionLabel("BREW PREVIEW")
            Spacer(Modifier.height(8.dp))
            CalculationSummaryCard(
                calculation = calc,
                isIce = state.brewMode == BrewMode.ICE,
                onTempShift = viewModel::onBrewTempShift,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            if (calc.steps.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                SectionLabel("BREW STEPS")
                Spacer(Modifier.height(8.dp))
                StepPreviewList(
                    steps = calc.steps,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

        }

        Spacer(Modifier.height(24.dp))
    }

    state.calculation?.let { calc ->
        StickyBrewBar(
            calculation = calc,
            isIce = state.brewMode == BrewMode.ICE,
            dial = state.otherSetting ?: state.grinderClicks.ifBlank { null },
            saveLabel = if (state.editingRecipeId != 0) "UPDATE" else "SAVE",
            onSave = viewModel::onSaveRecipeOpen,
            onStart = { onStartBrewing(calc) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        )
    }

    if (state.showSaveRecipeDialog) {
        state.calculation?.let { calc ->
            SaveRecipeDialog(
                currentTechniqueId = calc.technique.id,
                currentProcessId = state.selectedProcess?.id ?: 0,
                currentGrindSize = calc.grindSize,
                currentGrinderName = state.selectedGrinder?.name,
                currentGrinderSetting = state.grinderClicks.ifBlank { null },
                initialBeanName = state.editingBeanName,
                initialNotes = state.editingNotes,
                isUpdate = state.editingRecipeId != 0,
                currentTempMin = calc.tempMin,
                currentTempMax = calc.tempMax,
                currentRatio = state.ratio.replace(',', '.').toDoubleOrNull() ?: (calc.totalVolume / calc.coffeeWeight),
                currentCoffeeWeight = calc.coffeeWeight,
                currentIsIce = state.brewMode == BrewMode.ICE,
                currentIceWeight = if (state.brewMode == BrewMode.ICE) calc.iceWeight else null,
                onSave = viewModel::saveCurrentRecipe,
                onDismiss = viewModel::onSaveRecipeDismissed
            )
        }
    }

    // --- Bean Bottom Sheet ---
    if (state.showBeanPicker) {
        ModalBottomSheet(
            onDismissRequest = viewModel::onBeanPickerDismissed,
            sheetState = rememberModalBottomSheetState(),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            CoffeeBeanPickerSheet(
                beans = state.beans,
                selectedBean = state.selectedBean,
                onSelect = viewModel::onBeanSelected
            )
        }
    }
    } // Box
}

@Composable
private fun QuickActionChip(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = DarkSurfaceVariant
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp),
        letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 1.5f
    )
}


@Composable
private fun StickyBrewBar(
    calculation: BrewCalculation,
    isIce: Boolean,
    dial: String?,
    saveLabel: String,
    onSave: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ratio = calculation.totalVolume / calculation.coffeeWeight
    val ratioText = if (ratio == ratio.toLong().toDouble()) {
        ratio.toLong().toString()
    } else {
        "%.1f".format(ratio)
    }
    val summary = buildString {
        append("${formatWeight(calculation.coffeeWeight)}g")
        append(" · 1:$ratioText")
        append(" · ${tempRange(calculation.tempMin, calculation.tempMax)}")
        dial?.let { append(if (it.any(Char::isLetter)) " · $it" else " · dial $it") }
        if (isIce) append(" · ICE")
    }

    Surface(
        modifier = modifier,
        color = DarkCard,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelLarge,
                color = LimeGreen,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LimeGreen)
                ) {
                    Text(saveLabel, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .weight(2f)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LimeGreen,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("START BREWING", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CalculationSummaryCard(
    calculation: BrewCalculation,
    isIce: Boolean,
    onTempShift: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = DarkCard
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryItem(
                    label = "Total Water",
                    value = "${formatGrams(calculation.totalVolume)} g",
                    modifier = Modifier.weight(1f)
                )
                if (isIce) {
                    SummaryItem(
                        label = "Hot Water",
                        value = "${formatGrams(calculation.hotWaterVolume)} g",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryItem(
                        label = "Ice",
                        value = "${formatGrams(calculation.iceWeight)} g",
                        accent = IceBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // Temperature has its own row so − and + can be full 48 dp targets.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Temperature",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TempButton(symbol = "−", description = "Lower temperature") { onTempShift(-1) }
                Text(
                    text = tempRange(calculation.tempMin, calculation.tempMax),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = LimeGreen,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 72.dp)
                )
                TempButton(symbol = "+", description = "Raise temperature") { onTempShift(1) }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryItem(
                    label = "Grind",
                    value = calculation.grindSize.label,
                    modifier = Modifier.weight(1f)
                )
                SummaryItem(
                    label = "Time",
                    value = formatTotalTime(calculation.totalBrewTimeSec),
                    modifier = Modifier.weight(1f)
                )
            }
            if (calculation.processNote != null) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = LimeGreen.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = calculation.processNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = LimeGreen,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color = LimeGreen
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TempButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Text(
            text = symbol,
            color = LimeGreen,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge
        )
    }
}

/** Water and yield read in whole grams; a scale's 0.1 g only adds noise to a 250 g total. */
private fun formatGrams(weight: Double): String = "%.0f".format(weight)

private fun formatWeight(weight: Double): String =
    if (weight == weight.toLong().toDouble()) {
        weight.toLong().toString()
    } else {
        "%.1f".format(weight)
    }

private fun formatTotalTime(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (s == 0) "${m}m" else "${m}m ${s}s"
}
