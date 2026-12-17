package com.brewmaster.presentation.screen.cheatsheet

import com.brewmaster.presentation.component.tempRange
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.brewmaster.domain.model.CoffeeBean
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.presentation.theme.DarkCard
import com.brewmaster.presentation.theme.LimeGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheatSheetScreen(
    onNavigateBack: () -> Unit,
    viewModel: CheatSheetViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Brewing Cheat Sheet",
                        fontWeight = FontWeight.Bold,
                        color = LimeGreen
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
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
                onClick = viewModel::onAddBeanOpen,
                containerColor = LimeGreen,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Bean")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            // The bottom 96 dp keeps the last rows (water ppm) clear of the Add Bean button.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "PROCESS REFERENCE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 1.5f
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LimeGreen.copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Process", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LimeGreen, modifier = Modifier.weight(1.5f))
                        Text("Rest", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LimeGreen, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                        Text("Temp °C", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LimeGreen, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                        Text("Grind", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LimeGreen, textAlign = TextAlign.Center, modifier = Modifier.weight(1.2f))
                        Text("Ratio", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = LimeGreen, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    }
                }
            }

            items(state.processes) { process ->
                ProcessRow(process)
            }

            item {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkCard
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Special Notes",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LimeGreen
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Dense coffees such as Ethiopia and Kenya can take a coarser grind than other coffees.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = FontStyle.Italic
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "The resting days above are subjective, based on our own experience so far.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = FontStyle.Italic
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "BREW WATER",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 1.5f
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkCard
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "SCAA 2009",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LimeGreen
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Target 150 ppm. Accepted range 75–250 ppm. A TDS meter does not measure hardness or alkalinity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        brewWaters.forEach { water ->
                            WaterTdsRow(water)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            text = "Amidis and Cleo are maker claims. The other three brands publish no single TDS; their numbers are published readings, not a bottle spec.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = FontStyle.Italic
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "MY COFFEE BEANS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 1.5f
                )
            }

            if (state.beans.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkCard
                    ) {
                        Text(
                            text = "No beans yet. Tap + to add your coffee beans.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(state.beans) { bean ->
                    BeanCard(bean = bean, onDelete = { viewModel.onDeleteBean(bean.id) })
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (state.showAddBeanDialog) {
        AddBeanDialog(
            processes = state.processes,
            onDismiss = viewModel::onAddBeanDismissed,
            onSave = viewModel::onSaveBean
        )
    }
}

private data class WaterTds(
    val name: String,
    val tds: String,
    val detail: String
)

private val brewWaters = listOf(
    WaterTds("Amidis", "0 ppm", "Distilled. Below the range."),
    WaterTds("Cleo", "<10 ppm", "Below the range."),
    WaterTds("Nestlé Pure Life", "59, 66, 140 ppm", "Three meter readings."),
    WaterTds("Aqua", "63, 112, 162 ppm", "19 springs. Three readings."),
    WaterTds("Le Minerale", "173, 299, 388 ppm", "Three readings. 299 and 388 are above 250."),
    WaterTds("Pristine", "207 ppm", "One reading. Inside the range.")
)

@Composable
private fun WaterTdsRow(water: WaterTds) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = water.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = water.tds,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = LimeGreen
            )
        }
        Text(
            text = water.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProcessRow(process: CoffeeProcess) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = process.processName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1.5f)
            )
            Text(
                text = "${process.restingDays}d",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.8f)
            )
            Text(
                text = tempRange(process.tempMin, process.tempMax, ""),
                style = MaterialTheme.typography.bodySmall,
                color = LimeGreen,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.8f)
            )
            Text(
                // Break after the hyphen ("Medium-" / "Coarse"), never inside a word.
                text = process.grindRecommendation.label.replace("-", "-\n"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1.2f)
            )
            Text(
                text = "1:${process.ratioMin.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.8f)
            )
        }
    }
}

@Composable
private fun BeanCard(bean: CoffeeBean, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkCard
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bean.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${bean.origin} \u2022 ${bean.roastLevel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = LimeGreen.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = bean.processName,
                            style = MaterialTheme.typography.labelSmall,
                            color = LimeGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (bean.restingDays != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        ) {
                            Text(
                                text = "Rest ${bean.restingDays}d",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (!bean.notes.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bean.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                )
            }
        }
    }
}
