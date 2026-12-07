package com.brewmaster.presentation.screen.bean

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.brewmaster.data.AiKeyStore
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.roast.EZ_GRINDERS
import com.brewmaster.domain.roast.EzBrewAdvice
import com.brewmaster.domain.roast.EzBrewClient
import com.brewmaster.domain.roast.EzGrinderOption
import com.brewmaster.presentation.screen.brew.BeanBrewStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EzBrewScreen(
    onNavigateBack: () -> Unit,
    onReady: (BeanBrewStart) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var jpeg by remember { mutableStateOf<ByteArray?>(null) }
    var readsLight by remember { mutableStateOf(false) }
    var roastKnown by remember { mutableStateOf(false) }
    var roast by remember { mutableStateOf(RoastClass.OMNI) }
    var manual by remember { mutableStateOf(true) }
    var grinder by remember { mutableStateOf<EzGrinderOption?>(null) }
    var advice by remember { mutableStateOf<EzBrewAdvice?>(null) }
    var adviceFor by remember { mutableStateOf("") }
    var grindRequest by remember { mutableIntStateOf(0) }
    var usedDevice by remember { mutableStateOf(false) }
    var failureReason by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bitmap = decodePreview(context, uri) ?: return@rememberLauncherForActivityResult
        photo = bitmap
        jpeg = bitmapToJpeg(bitmap)
        advice = null
        roastKnown = false
        usedDevice = false
    }

    fun grinderText() = grinder?.label.orEmpty()

    fun loadGrind(option: EzGrinderOption) {
        grinder = option
        advice = null
        adviceFor = ""
        failureReason = ""
        val generation = grindRequest + 1
        grindRequest = generation
        val bytes = jpeg
        val key = AiKeyStore.read(context)
        val name = option.label
        busy = true
        scope.launch {
            val remote = if (bytes != null && key.isNotBlank()) {
                withContext(Dispatchers.IO) { EzBrewClient.advise(key, bytes, manual, name) }
            } else {
                null
            }
            if (generation != grindRequest) return@launch
            val answer = remote?.advice
            if (answer != null) {
                advice = answer
                adviceFor = name
                failureReason = ""
                usedDevice = false
            } else {
                failureReason = when {
                    key.isBlank() -> "API key is empty."
                    remote?.error != null -> remote.error
                    else -> "OpenAI replied without a grind setting for $name."
                }
                advice = EzBrewClient.fallback(roast, manual, name)
                adviceFor = name
                usedDevice = true
            }
            busy = false
        }
    }

    val shownAdvice = advice?.takeIf { adviceFor == grinder?.label && adviceFor.isNotBlank() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Ez Brew  $step/5", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (step == 1) onNavigateBack() else step -= 1
                    }) {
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
            when (step) {
                1 -> {
                    Text("Photo of the beans", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Color and surface only. Printed roast names are ignored.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) {
                        Text(if (photo == null) "Choose photo" else "Choose another photo")
                    }
                    photo?.let {
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Beans",
                                modifier = Modifier.fillMaxWidth().height(220.dp),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    NextButton(enabled = photo != null && !busy, label = "Next") {
                        step = 2
                        val bytes = jpeg
                        val key = AiKeyStore.read(context)
                        if (bytes == null) {
                            usedDevice = true
                            roastKnown = false
                            failureReason = "The photo could not be read."
                            return@NextButton
                        }
                        if (key.isBlank()) {
                            usedDevice = true
                            roastKnown = false
                            failureReason = "API key is empty."
                            return@NextButton
                        }
                        busy = true
                        scope.launch {
                            val read = withContext(Dispatchers.IO) { EzBrewClient.readRoast(key, bytes) }
                            busy = false
                            val answer = read.advice
                            if (answer == null) {
                                usedDevice = true
                                roastKnown = false
                                failureReason = read.error ?: "The Cursor call failed."
                            } else {
                                usedDevice = false
                                failureReason = ""
                                roastKnown = true
                                roast = answer.roast
                                readsLight = answer.readsLight
                                if (answer.readsLight) manual = true
                            }
                        }
                    }
                }
                2 -> {
                    Text("How do you want to brew?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (busy) {
                        CircularProgressIndicator()
                    } else if (readsLight && roastKnown) {
                        Text("This roast reads light. Manual is recommended.", color = MaterialTheme.colorScheme.primary)
                    } else if (usedDevice) {
                        Text(
                            "Using the on-device suggestion. $failureReason Choose a roast class.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RoastClass.entries.forEach { option ->
                                FilterChip(
                                    selected = roast == option,
                                    onClick = { roast = option },
                                    label = { Text(option.label) }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = manual, onClick = {
                            manual = true
                            advice = null
                            adviceFor = ""
                        }, label = { Text("Manual") })
                        FilterChip(selected = !manual, onClick = {
                            manual = false
                            advice = null
                            adviceFor = ""
                        }, label = { Text("Espresso") })
                    }
                    NextButton(enabled = !busy, label = "Next") { step = 3 }
                }
                3 -> {
                    Text("Grind size", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Choose a grinder. Timemore Sculptor 078 is about 25 µm of burr travel per step.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    EZ_GRINDERS.forEach { option ->
                        FilterChip(
                            selected = grinder == option,
                            onClick = { if (!busy || grinder != option) loadGrind(option) },
                            label = { Text(option.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (busy) {
                        Text("Getting a grind for ${grinderText()}…")
                        CircularProgressIndicator()
                    }
                    shownAdvice?.let { show ->
                        if (show.fromDevice) {
                            Text(
                                "Using the on-device suggestion. $failureReason",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "Grind for ${grinderText()}: ${show.grindSetting}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    NextButton(enabled = shownAdvice != null && !busy, label = "Next") {
                        step = 4
                    }
                }
                4 -> {
                    val show = advice
                    Text("Method and temperature", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (show == null) {
                        Text("Go back and get a grind setting first.")
                    } else {
                        if (show.fromDevice) {
                            Text(
                                "Using the on-device suggestion. $failureReason",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(show.methodName, fontWeight = FontWeight.SemiBold)
                                Text("${show.tempMin}–${show.tempMax}°C")
                                Text("Grind: ${show.grindSetting}")
                            }
                        }
                        NextButton(enabled = true, label = "Next") { step = 5 }
                    }
                }
                else -> {
                    val show = advice
                    Text("Ready to Brew?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Opens the brew screen with these choices. You can still change them.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (show != null) {
                        Text("${show.methodName} · ${show.tempMin}–${show.tempMax}°C · ${show.grindSetting}")
                        Button(
                            onClick = {
                                val plan = if (manual) show else show
                                val grind = if (manual) {
                                    com.brewmaster.domain.model.planFor(show.roast).manualGrind
                                } else {
                                    com.brewmaster.domain.model.planFor(show.roast).espressoGrind
                                }
                                onReady(
                                    BeanBrewStart(
                                        techniqueId = plan.methodId,
                                        grindSize = grind,
                                        tempMin = plan.tempMin,
                                        tempMax = plan.tempMax,
                                        dial = plan.grindSetting.substringBefore(" ").ifBlank { plan.grindSetting },
                                        grinderId = grinder?.dashboardId
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Ready to Brew?", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NextButton(enabled: Boolean, label: String, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

private fun bitmapToJpeg(bitmap: Bitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
    return out.toByteArray()
}

private fun decodePreview(context: android.content.Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}
