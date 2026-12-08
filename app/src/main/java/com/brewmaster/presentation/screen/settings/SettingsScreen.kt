package com.brewmaster.presentation.screen.settings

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.brewmaster.domain.gear.DripperType
import com.brewmaster.domain.gear.Drippers

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    var key by remember { mutableStateOf(AiKeyStore.read(context)) }
    var saved by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var ownedDrippers by remember { mutableStateOf(GearStore.drippers(context).map { it.id }.toSet()) }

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
                        FilterChip(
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
        }
    }
}
