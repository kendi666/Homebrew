package com.brewmaster.presentation.screen.settings

import com.brewmaster.presentation.component.BrewChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.brewmaster.data.AiKeyStore
import com.brewmaster.data.GearStore
import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.gear.DripperType
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.gear.Waters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    var key by remember { mutableStateOf(AiKeyStore.read(context)) }
    var saved by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var ownedDrippers by remember { mutableStateOf(GearStore.drippers(context).map { it.id }.toSet()) }
    var waterId by remember { mutableStateOf(GearStore.waterId(context)) }
    var modelText by remember { mutableStateOf(AiKeyStore.model(context)) }
    var modelResult by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var ppmText by remember { mutableStateOf(GearStore.customPpm(context)?.toString().orEmpty()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = "API key for Ez Brew. An OpenAI key (sk-) reads the photo. A Cursor key (crsr_) cannot. It stays on this phone and is left out of backups.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = key,
                onValueChange = {
                    key = it
                    saved = false
                },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { visible = !visible },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Text(if (visible) "Hide" else "Show")
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    AiKeyStore.write(context, key)
                    saved = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
            if (saved) {
                Spacer(Modifier.height(8.dp))
                Text("Saved on this phone.", color = MaterialTheme.colorScheme.primary)
            }

            // The model is a field in each request, so any model the key's account can use works.
            Spacer(Modifier.height(28.dp))
            Text("AI model", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Which OpenAI model answers Ez Brew and the journal. Bigger models reason better about beans and " +
                    "methods but cost more per call (Ez Brew makes 1–3 calls per brew). The photo steps need a model " +
                    "that accepts images. Tap Test to see whether your key can use it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OpenAiChat.SUGGESTED_MODELS.forEach { name ->
                    BrewChip(
                        selected = modelText.trim() == name,
                        onClick = {
                            modelText = name
                            modelResult = ""
                            AiKeyStore.writeModel(context, name)
                        },
                        label = { Text(if (name == OpenAiChat.DEFAULT_MODEL) "$name · default" else name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = modelText,
                onValueChange = {
                    modelText = it
                    modelResult = ""
                    AiKeyStore.writeModel(context, it)
                },
                label = { Text("Model name (as in OpenAI's model list)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                enabled = !testing && key.isNotBlank(),
                onClick = {
                    testing = true
                    modelResult = ""
                    val keyNow = key.trim()
                    scope.launch {
                        AiKeyStore.read(context)
                        modelResult = withContext(Dispatchers.IO) { OpenAiChat.test(keyNow) }
                        testing = false
                    }
                }
            ) {
                Text(if (testing) "Testing…" else "Test this model")
            }
            if (modelResult.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = modelResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (modelResult.startsWith("OK")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }

            // My gear: the drippers Ez Brew may pick a recipe for. Saved as soon as one is tapped.
            Spacer(Modifier.height(28.dp))
            Text("My gear · drippers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Tick the drippers you own. Ez Brew only suggests methods they can brew. " +
                    "Not listed? Pick the \"Other\" with the same shape.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            DripperType.entries.forEach { type ->
                Spacer(Modifier.height(12.dp))
                Text(type.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Drippers.ALL.filter { it.type == type }.forEach { dripper ->
                        val owned = dripper.id in ownedDrippers
                        BrewChip(
                            selected = owned,
                            onClick = {
                                ownedDrippers = if (owned) ownedDrippers - dripper.id else ownedDrippers + dripper.id
                                GearStore.setDrippers(context, ownedDrippers)
                            },
                            label = { Text(dripper.name) }
                        )
                    }
                }
            }

            // My gear: the water usually brewed with. Ez Brew starts from it and the AI is told its minerals.
            Spacer(Modifier.height(28.dp))
            Text("My gear · water", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Minerals in the water change extraction: very soft water tastes flat, very hard water mutes acidity. " +
                    "Numbers are maker claims or published readings (SCA target 150 ppm, range 75–250).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Waters.ALL.forEach { water ->
                    BrewChip(
                        selected = waterId == water.id,
                        onClick = {
                            waterId = if (waterId == water.id) null else water.id
                            GearStore.setWater(context, waterId)
                        },
                        label = { Text("${water.name} · ${water.ppmText}") }
                    )
                }
                BrewChip(
                    selected = waterId == Waters.CUSTOM_ID,
                    onClick = {
                        waterId = if (waterId == Waters.CUSTOM_ID) null else Waters.CUSTOM_ID
                        GearStore.setWater(context, waterId, ppmText.toIntOrNull())
                    },
                    label = { Text("I know my ppm") }
                )
            }
            if (waterId == Waters.CUSTOM_ID) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ppmText,
                    onValueChange = { text ->
                        ppmText = text.filter { it.isDigit() }.take(4)
                        ppmText.toIntOrNull()?.let { GearStore.setWater(context, Waters.CUSTOM_ID, it) }
                    },
                    label = { Text("Water TDS (ppm)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
