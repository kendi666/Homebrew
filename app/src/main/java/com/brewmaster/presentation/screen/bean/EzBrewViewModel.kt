package com.brewmaster.presentation.screen.bean

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brewmaster.data.AiKeyStore
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.model.planFor
import com.brewmaster.domain.roast.EzBrewAdvice
import com.brewmaster.domain.roast.EzBrewClient
import com.brewmaster.domain.roast.EzGrinderOption
import com.brewmaster.domain.usecase.GetGrindersUseCase
import com.brewmaster.presentation.screen.brew.BeanBrewStart
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/**
 * Ez Brew wizard state. Lives in a ViewModel so a rotation keeps the photo, the
 * step and any request in flight. Every OpenAI call runs in its own Job; changing
 * the photo, the roast, Manual/Espresso or the grinder cancels the old Job, so a
 * late reply can never land on choices it was not asked for.
 */
@HiltViewModel
class EzBrewViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val getGrinders: GetGrindersUseCase
) : ViewModel() {

    var step by mutableIntStateOf(1)
        private set
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    private var jpeg: ByteArray? = null

    var roast by mutableStateOf(RoastClass.OMNI)
        private set
    var readsLight by mutableStateOf(false)
        private set
    /** True while [roast] is the value read from the current photo. */
    var roastFromPhoto by mutableStateOf(false)
        private set
    /** True once the person picked a roast chip for the current photo. */
    private var roastChosen = false
    var roastFailure by mutableStateOf("")
        private set
    var readingRoast by mutableStateOf(false)
        private set

    var manual by mutableStateOf(true)
        private set
    var grinder by mutableStateOf<EzGrinderOption?>(null)
        private set
    var advice by mutableStateOf<EzBrewAdvice?>(null)
        private set
    var adviceFailure by mutableStateOf("")
        private set
    var loadingGrind by mutableStateOf(false)
        private set

    val busy: Boolean get() = readingRoast || loadingGrind

    private var roastJob: Job? = null
    private var grindJob: Job? = null
    private var photoJob: Job? = null

    // ------------------------------------------------------------ navigation

    /** Back arrow. Leaving a step drops whatever that step was still waiting for. */
    fun back(onExit: () -> Unit) {
        if (step == 1) {
            onExit()
            return
        }
        if (step == 2) cancelRoast()
        if (step == 3) cancelGrind()
        step -= 1
    }

    // ------------------------------------------------------------ step 1: photo

    fun onPhotoPicked(uri: Uri) {
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                val bitmap = decodePreview(uri) ?: return@withContext null
                bitmap to bitmapToJpeg(bitmap)
            } ?: return@launch
            cancelRoast()
            photo = decoded.first
            jpeg = decoded.second
            // A new photo is a new bean: nothing read from the old one carries over.
            roast = RoastClass.OMNI
            readsLight = false
            roastFromPhoto = false
            roastChosen = false
            roastFailure = ""
            grinder = null
            clearAdvice()
        }
    }

    fun nextFromPhoto() {
        val bytes = jpeg ?: return
        step = 2
        if (roastFromPhoto || roastChosen || readingRoast) return
        val key = AiKeyStore.read(context)
        if (key.isBlank()) {
            roastFailure = "API key is empty."
            return
        }
        roastFailure = ""
        readingRoast = true
        roastJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { EzBrewClient.readRoast(key, bytes) }
            readingRoast = false
            val read = outcome.read
            if (read == null) {
                roastFailure = outcome.error ?: "The OpenAI call failed."
            } else {
                roastFailure = ""
                roast = read.roast
                readsLight = read.readsLight
                roastFromPhoto = true
                if (read.readsLight && !manual) {
                    manual = true
                    clearAdvice()
                }
            }
        }
    }

    // ------------------------------------------------------------ step 2: roast + brew choice

    fun chooseRoast(option: RoastClass) {
        if (readingRoast) return
        roastChosen = true
        if (option == roast) return
        roast = option
        readsLight = option == RoastClass.FILTER
        roastFromPhoto = false
        clearAdvice()
    }

    fun chooseManual(value: Boolean) {
        if (manual == value) return
        manual = value
        clearAdvice()
    }

    fun nextFromBrewChoice() {
        if (readingRoast) return
        step = 3
        // Coming back after changing the roast or Manual/Espresso: ask again for the same grinder.
        val current = grinder
        if (current != null && advice == null && !loadingGrind) loadGrind(current)
    }

    // ------------------------------------------------------------ step 3: grinder

    fun chooseGrinder(option: EzGrinderOption) {
        if (option == grinder && (loadingGrind || advice != null)) return
        loadGrind(option)
    }

    private fun loadGrind(option: EzGrinderOption) {
        clearAdvice()
        grinder = option
        val roastNow = roast
        val lightNow = readsLight
        val manualNow = manual
        val key = AiKeyStore.read(context)
        if (key.isBlank()) {
            adviceFailure = "API key is empty."
            advice = EzBrewClient.fallback(roastNow, lightNow, manualNow, option)
            return
        }
        loadingGrind = true
        grindJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                EzBrewClient.advise(key, roastNow, lightNow, manualNow, option)
            }
            loadingGrind = false
            val answer = outcome.advice
            if (answer != null) {
                adviceFailure = ""
                advice = answer
            } else {
                adviceFailure = outcome.error ?: "OpenAI replied without a grind setting for ${option.label}."
                advice = EzBrewClient.fallback(roastNow, lightNow, manualNow, option)
            }
        }
    }

    fun nextFromGrind() {
        if (advice != null && !loadingGrind) step = 4
    }

    fun nextFromMethod() {
        if (advice != null) step = 5
    }

    // ------------------------------------------------------------ step 5: hand-off

    /**
     * What the brew screen opens with. The grind category comes from the dial the
     * advice gave, so the calculation and the dial agree. Null for espresso: the
     * brew screen only runs manual methods.
     */
    fun startPlan(): BeanBrewStart? {
        val show = advice ?: return null
        if (show.espresso || show.methodId.isBlank()) return null
        val option = grinder
        val wheelGrinder = option?.dashboardId?.let { id -> getGrinders().find { it.id == id } }
        val dial = show.dashboardDial?.toDoubleOrNull()
        val grindSize = if (wheelGrinder != null && dial != null) {
            wheelGrinder.grindSizeForDial(dial) ?: wheelGrinder.nearestGrindSize(wheelGrinder.dialToClicks(dial))
        } else {
            EzBrewClient.grindSizeOffWheel(option, show.grindSetting) ?: planFor(show.roast).manualGrind
        }
        val offWheel = option != null && option.dashboardId == null
        return BeanBrewStart(
            techniqueId = show.methodId,
            grindSize = grindSize,
            tempMin = show.tempMin,
            tempMax = show.tempMax,
            dial = show.dashboardDial,
            grinderId = option?.dashboardId,
            otherGrinder = option?.label?.takeIf { offWheel },
            otherSetting = show.grindSetting.takeIf { offWheel }
        )
    }

    // ------------------------------------------------------------ helpers

    private fun clearAdvice() {
        cancelGrind()
        advice = null
        adviceFailure = ""
    }

    private fun cancelGrind() {
        grindJob?.cancel()
        grindJob = null
        loadingGrind = false
    }

    private fun cancelRoast() {
        roastJob?.cancel()
        roastJob = null
        readingRoast = false
    }

    private fun bitmapToJpeg(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
        return out.toByteArray()
    }

    private fun decodePreview(uri: Uri): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
