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
import com.brewmaster.data.GearStore
import com.brewmaster.domain.gear.BrewStyle
import com.brewmaster.domain.gear.Dripper
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.gear.Water
import com.brewmaster.domain.gear.Waters
import com.brewmaster.domain.model.CoffeeBean
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.roast.BeanInfo
import com.brewmaster.domain.roast.EzBrewClient
import com.brewmaster.domain.roast.EzGrind
import com.brewmaster.domain.roast.EzGrinderOption
import com.brewmaster.domain.roast.EzPlan
import com.brewmaster.domain.roast.EzTaste
import com.brewmaster.domain.roast.GrindBridge
import com.brewmaster.domain.roast.MethodChoice
import com.brewmaster.domain.coach.Calibration
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.usecase.GetBeansUseCase
import com.brewmaster.domain.usecase.GetBrewLogsUseCase
import com.brewmaster.domain.usecase.GetTechniquesUseCase
import com.brewmaster.domain.usecase.GetProcessPresetsUseCase
import com.brewmaster.domain.usecase.SaveBeanUseCase
import com.brewmaster.presentation.screen.brew.BeanBrewStart
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Ez Brew wizard: 1 bean photo, 2 bag info, 3 roast + brew + taste target,
 * 4 grinder, 5 recipe, 6 ready.
 *
 * OpenAI is asked once per bean, roast, brew choice and taste target for a single
 * recipe. Its grind is one reference value, so picking another grinder is a local
 * conversion: instant, and the same every time. Every call runs in its own Job;
 * changing what it depended on cancels it, so a late reply never lands on new choices.
 */
@HiltViewModel
class EzBrewViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    getBeans: GetBeansUseCase,
    getProcesses: GetProcessPresetsUseCase,
    getBrewLogs: GetBrewLogsUseCase,
    getTechniques: GetTechniquesUseCase,
    private val saveBean: SaveBeanUseCase
) : ViewModel() {

    // ------------------------------------------------------------ journal
    private var logs by mutableStateOf<List<BrewLog>>(emptyList())
    private val techniqueNames: Map<String, String> = getTechniques().associate { it.id to it.name }

    /** Earlier journal brews of these beans, newest first. */
    val beanHistory: List<BrewLog>
        get() {
            val name = bean.displayName.trim()
            if (name.isBlank()) return emptyList()
            return logs.filter { Calibration.sameBean(it, name) }.sortedByDescending { it.createdAt }
        }

    /** The latest brew of these beans that tasted balanced: the reference recipe. */
    val reference: BrewLog?
        get() {
            val ids = Calibration.referenceIds(logs)
            return beanHistory.firstOrNull { it.id in ids }
        }

    /** The reference as a recipe on the current dripper, style and grinder; null when it cannot be repeated here. */
    val referencePlan: EzPlan?
        get() = reference?.let {
            EzBrewClient.planFromReference(it, roast, readsLight, taste, dripper.takeIf { manual }, style.takeIf { manual })
        }

    /** True while the recipe shown is the journal's reference brew, repeated as it was. */
    var usingReference by mutableStateOf(false)
        private set

    fun techniqueName(id: String): String = techniqueNames[id] ?: id

    companion object {
        const val STEPS = 6
    }

    var step by mutableIntStateOf(1)
        private set

    // ------------------------------------------------------------ photo + roast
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
    /** What the photo said, kept to show next to what the bag says. */
    var photoRoast by mutableStateOf<RoastClass?>(null)
        private set
    private var roastChosen = false
    var roastFailure by mutableStateOf("")
        private set
    var readingRoast by mutableStateOf(false)
        private set

    // ------------------------------------------------------------ bag info
    var bean by mutableStateOf(BeanInfo())
        private set
    var readingLabel by mutableStateOf(false)
        private set
    var labelFailure by mutableStateOf("")
        private set
    var savedBeans by mutableStateOf<List<CoffeeBean>>(emptyList())
        private set
    var processes by mutableStateOf<List<CoffeeProcess>>(emptyList())
        private set

    // ------------------------------------------------------------ brew choice + taste
    var manual by mutableStateOf(true)
        private set
    var taste by mutableStateOf(EzTaste.BALANCED)
        private set

    // ------------------------------------------------------------ dripper + water temperature
    /** The drippers from My gear; the whole catalogue when none are set. */
    var drippers by mutableStateOf<List<Dripper>>(emptyList())
        private set
    var hasGear by mutableStateOf(false)
        private set
    var dripper by mutableStateOf<Dripper?>(null)
        private set
    /** False: the AI picks the temperature. True: [fixedTemp] is used as is. */
    var tempFixed by mutableStateOf(false)
        private set
    var fixedTemp by mutableIntStateOf(92)
        private set

    /** Coffee dose in g, remembered between brews. */
    var dose by mutableStateOf(15.0)
        private set

    /** Percolation or immersion. Only the styles the chosen dripper can do are offered. */
    var style by mutableStateOf(BrewStyle.PERCOLATION)
        private set
    val styles: List<BrewStyle>
        get() = dripper?.styles?.ifEmpty { null } ?: BrewStyle.entries.toList()

    /** Brew water, starting from My gear. Its minerals go to the AI. */
    var water by mutableStateOf<Water?>(null)
        private set
    var waterOptions by mutableStateOf<List<Water>>(Waters.ALL)
        private set
    private var waterLoaded = false

    // ------------------------------------------------------------ recipe + grinder
    var plan by mutableStateOf<EzPlan?>(null)
        private set
    var planFailure by mutableStateOf("")
        private set
    var loadingPlan by mutableStateOf(false)
        private set
    var grinder by mutableStateOf<EzGrinderOption?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    /**
     * A method the person picked at the recipe step instead of the AI's choice.
     * Null means the AI chooses. Switching re-asks the AI to refit grind, ratio
     * and temperature to that method; answers are cached per method.
     */
    var chosenMethod by mutableStateOf<String?>(null)
        private set

    /** The methods on offer for the dripper and brew style. */
    val methodOptions: List<MethodChoice>
        get() = EzBrewClient.methodOptions(dripper.takeIf { manual }, style.takeIf { manual })

    /** The recipe the AI chose freely for these choices, to compare a picked method against. */
    val aiPick: EzPlan?
        get() = planCache[currentKey().copy(methodId = null)]

    /** The recipe's grind on the chosen grinder. */
    val grind: EzGrind?
        get() {
            val current = plan ?: return null
            val option = grinder ?: return null
            return GrindBridge.convert(current.c40Clicks, option, current.espresso)
        }

    val busy: Boolean get() = readingRoast || readingLabel || loadingPlan || saving

    /** Everything a recipe depends on. Same key, same recipe: no second call. */
    private data class PlanKey(
        val roast: RoastClass,
        val readsLight: Boolean,
        val manual: Boolean,
        val taste: EzTaste,
        val bean: BeanInfo,
        val dripperId: String?,
        val fixedTemp: Int?,
        val style: BrewStyle?,
        /** The water's name; a measured ppm is part of it. */
        val water: String?,
        /** A method the person picked; null when the AI chooses. */
        val methodId: String?,
        val dose: Double,
        /** The journal entries the AI was shown; a new brew of these beans asks again. */
        val journal: String,
        /** The model that answered; another model is asked afresh, so models can be compared. */
        val model: String
    )

    private val planCache = mutableMapOf<PlanKey, EzPlan>()
    private var planKey: PlanKey? = null

    private var roastJob: Job? = null
    private var labelJob: Job? = null
    private var planJob: Job? = null
    private var photoJob: Job? = null

    init {
        viewModelScope.launch { getBeans().collect { savedBeans = it } }
        viewModelScope.launch { getProcesses().collect { processes = it } }
        viewModelScope.launch { getBrewLogs().collect { logs = it } }
        loadGear()
    }

    /** My gear may have changed in Settings since the wizard opened. */
    private fun loadGear() {
        if (!waterLoaded) GearStore.lastDose(context)?.let { dose = it }
        val mine = GearStore.water(context)
        waterOptions = Waters.ALL + listOfNotNull(mine?.takeIf { it.id == Waters.CUSTOM_ID })
        if (!waterLoaded) {
            water = mine
            waterLoaded = true
        }
        val owned = GearStore.drippers(context)
        hasGear = owned.isNotEmpty()
        drippers = owned.ifEmpty { Drippers.ALL }
        val last = GearStore.lastDripper(context)
        dripper = when {
            dripper != null && dripper in drippers -> dripper
            last != null && last in drippers -> last
            owned.size == 1 -> owned.first()
            else -> null
        }
        if (style !in styles) style = styles.first()
    }

    /** The app's process preset for the current beans. */
    val preset: CoffeeProcess?
        get() = if (bean.isEmpty) null else bean.preset(processes)

    // ------------------------------------------------------------ navigation

    fun back(onExit: () -> Unit) {
        when (step) {
            1 -> {
                onExit()
                return
            }
            2 -> {
                labelJob?.cancel()
                readingLabel = false
            }
            4 -> cancelPlan()
        }
        step -= 1
    }

    // ------------------------------------------------------------ step 1: bean photo

    fun onPhotoPicked(uri: Uri) {
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) { decode(uri) } ?: return@launch
            cancelRoast()
            photo = decoded.first
            jpeg = decoded.second
            resetRoast()
        }
    }

    fun skipPhoto() {
        cancelRoast()
        photo = null
        jpeg = null
        resetRoast()
        step = 2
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
            } else if (!roastChosen) {
                roastFailure = ""
                roast = read.roast
                readsLight = read.readsLight
                photoRoast = read.roast
                roastFromPhoto = true
                if (read.readsLight) manual = true
            } else {
                photoRoast = read.roast
            }
        }
    }

    // ------------------------------------------------------------ step 2: bag info

    fun onLabelPicked(uri: Uri) {
        labelJob?.cancel()
        labelFailure = ""
        val key = AiKeyStore.read(context)
        if (key.isBlank()) {
            labelFailure = "API key is empty, so the label cannot be read. Type the details below."
            return
        }
        readingLabel = true
        labelJob = viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { decode(uri)?.second }
            if (bytes == null) {
                readingLabel = false
                labelFailure = "The photo could not be read."
                return@launch
            }
            val names = processes.map { it.processName }
            val outcome = withContext(Dispatchers.IO) { EzBrewClient.readLabel(key, bytes, names) }
            readingLabel = false
            val info = outcome.info
            if (info == null) {
                labelFailure = outcome.error ?: "The label could not be read."
            } else {
                labelFailure = ""
                bean = info
            }
        }
    }

    fun chooseSavedBean(saved: CoffeeBean) {
        labelJob?.cancel()
        readingLabel = false
        labelFailure = ""
        bean = BeanInfo.from(saved)
    }

    /** Edits a field. A saved bean that is edited is still the same saved bean. */
    fun editBean(change: (BeanInfo) -> BeanInfo) {
        bean = change(bean)
    }

    fun clearBean() {
        labelJob?.cancel()
        readingLabel = false
        labelFailure = ""
        bean = BeanInfo()
    }

    fun nextFromBean() {
        if (readingLabel) return
        loadGear()
        // The roaster's temperature and ratio go to the AI as a hint; they do not lock anything here.
        // The bag's roast is the starting point when the photo did not settle it.
        if (!roastFromPhoto && !roastChosen) {
            roastFromBag()?.let { fromBag ->
                roast = fromBag
                readsLight = fromBag == RoastClass.FILTER
            }
        }
        step = 3
    }

    /** The roast class the bag states, if it states one. */
    fun roastFromBag(): RoastClass? {
        val key = bean.roastLevel.lowercase(Locale.ROOT)
        return when {
            key.isBlank() -> null
            "espresso" in key || "dark" in key -> RoastClass.ESPRESSO
            "omni" in key || ("medium" in key && "light" !in key) -> RoastClass.OMNI
            "filter" in key || "light" in key || "nordic" in key -> RoastClass.FILTER
            else -> null
        }
    }

    // ------------------------------------------------------------ step 3: roast, brew, taste

    fun chooseRoast(option: RoastClass) {
        if (readingRoast) return
        roastChosen = true
        if (option == roast) return
        roast = option
        readsLight = option == RoastClass.FILTER
        roastFromPhoto = false
        dropPlan()
    }

    fun chooseManual(value: Boolean) {
        if (manual == value) return
        manual = value
        dropPlan()
    }

    fun chooseTaste(value: EzTaste) {
        if (taste == value) return
        taste = value
        dropPlan()
    }

    /** Tap the chosen dripper again to clear it (then every method is allowed). */
    fun chooseDripper(value: Dripper) {
        dripper = if (dripper == value) null else value
        GearStore.setLastDripper(context, dripper?.id)
        if (style !in styles) style = styles.first()
        dropMethodIfNotAllowed()
        dropPlan()
    }

    /** Dose in half grams, 8–40 g. The brew screen opens with it. */
    fun changeDose(delta: Double) {
        val next = ((dose + delta) * 2).roundToInt() / 2.0
        chooseDose(next)
    }

    /** Named chooseDose: setDose would clash with the setter of [dose]. */
    fun chooseDose(value: Double) {
        val next = value.coerceIn(8.0, 40.0)
        if (next == dose) return
        dose = next
        GearStore.setLastDose(context, next)
        dropPlan()
    }

    fun chooseStyle(value: BrewStyle) {
        if (style == value || value !in styles) return
        style = value
        dropMethodIfNotAllowed()
        dropPlan()
    }

    /** A picked method that the new dripper or style cannot brew goes back to the AI's choice. */
    private fun dropMethodIfNotAllowed() {
        val picked = chosenMethod ?: return
        if (!Drippers.allows(dripper, picked, style)) chosenMethod = null
    }

    /**
     * Recipe step: brew with another method. Null hands the choice back to the AI.
     * The recipe is asked again for that method (grind, ratio, temperature refit).
     */
    fun chooseMethod(id: String?) {
        val next = id?.takeIf { pick -> methodOptions.any { it.id == pick } }
        if (next == chosenMethod && !usingReference) return
        chosenMethod = next
        usingReference = false
        requestPlan()
    }

    /** Recipe step: repeat the journal's balanced brew of these beans as it was. */
    fun useReference() {
        val repeat = referencePlan ?: return
        cancelPlan()
        planKey = null
        planFailure = ""
        chosenMethod = null
        usingReference = true
        plan = repeat
    }

    /** Tap the chosen water again to clear it. */
    fun chooseWater(value: Water) {
        water = if (water == value) null else value
        dropPlan()
    }

    /** "I set it" starts from the roaster's temperature when the bag gave one. */
    fun chooseTempFixed(value: Boolean) {
        if (tempFixed == value) return
        if (value) bean.suggestedTemp()?.let { fixedTemp = it }
        tempFixed = value
        dropPlan()
    }

    fun changeTemp(delta: Int) {
        val next = (fixedTemp + delta).coerceIn(if (manual) 80 else 85, if (manual) 100 else 98)
        if (next == fixedTemp && tempFixed) return
        fixedTemp = next
        tempFixed = true
        dropPlan()
    }

    fun nextFromBrewChoice() {
        if (readingRoast) return
        step = 4
        requestPlan()
    }

    // ------------------------------------------------------------ step 4: recipe + grinder

    fun chooseGrinder(option: EzGrinderOption) {
        grinder = option
    }

    fun retryPlan() {
        val key = currentKey()
        planCache.remove(key)
        planKey = null
        plan = null
        requestPlan()
    }

    private fun currentKey() = PlanKey(
        roast, readsLight, manual, taste, bean,
        dripperId = dripper?.id.takeIf { manual },
        fixedTemp = fixedTemp.takeIf { tempFixed },
        style = style.takeIf { manual },
        water = water?.name,
        methodId = chosenMethod?.takeIf { manual && Drippers.allows(dripper, it, style) },
        dose = dose,
        journal = beanHistory.take(4).joinToString(",") { it.id.toString() },
        model = AiKeyStore.model(context)
    )

    private fun requestPlan() {
        val key = currentKey()
        if (planKey == key && (plan != null || loadingPlan)) return
        cancelPlan()
        usingReference = false
        planKey = key
        plan = null
        planFailure = ""
        planCache[key]?.let { cached ->
            plan = cached
            return
        }
        val presetNow = preset
        val dripperNow = Drippers.byId(key.dripperId)
        val waterNow = water
        val apiKey = AiKeyStore.read(context)
        if (apiKey.isBlank()) {
            planFailure = "API key is empty."
            plan = EzBrewClient.fallbackPlan(key.roast, key.readsLight, !key.manual, key.taste, presetNow, dripperNow, key.fixedTemp, key.bean, key.style, waterNow, key.methodId)
            return
        }
        loadingPlan = true
        planJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                EzBrewClient.plan(
                    apiKey, key.roast, key.readsLight, !key.manual, key.taste, key.bean, presetNow, dripperNow,
                    key.fixedTemp, key.style, waterNow, key.methodId, key.dose,
                    history = beanHistory, reference = reference, techniqueNames = techniqueNames
                )
            }
            loadingPlan = false
            val answer = outcome.plan
            if (answer != null) {
                planCache[key] = answer
                planFailure = ""
                plan = answer
            } else {
                planFailure = outcome.error ?: "OpenAI gave no recipe."
                plan = EzBrewClient.fallbackPlan(key.roast, key.readsLight, !key.manual, key.taste, presetNow, dripperNow, key.fixedTemp, key.bean, key.style, waterNow, key.methodId)
            }
        }
    }

    fun nextFromGrind() {
        if (plan != null && grinder != null && !loadingPlan) step = 5
    }

    fun nextFromRecipe() {
        if (plan != null && !loadingPlan) step = 6
    }

    // ------------------------------------------------------------ step 6: hand-off

    /**
     * Saves the beans (when there is bag info) so the brew screen and the journal
     * carry their name, then hands the recipe to the brew screen. Espresso has no
     * hand-off: the brew screen runs manual methods only.
     */
    fun ready(onReady: (BeanBrewStart) -> Unit) {
        val current = plan ?: return
        val option = grinder ?: return
        val converted = grind ?: return
        if (current.espresso || current.methodId.isBlank() || saving) return
        saving = true
        viewModelScope.launch {
            val savedBean = runCatching { storeBean() }.getOrNull()
            saving = false
            val offWheel = converted.wheelLabel == null
            onReady(
                BeanBrewStart(
                    techniqueId = current.methodId,
                    grindSize = converted.grindSize,
                    tempMin = current.tempMin,
                    tempMax = current.tempMax,
                    dial = converted.wheelLabel,
                    grinderId = option.dashboardId.takeIf { !offWheel },
                    otherGrinder = option.label.takeIf { offWheel },
                    otherSetting = converted.display.takeIf { offWheel },
                    ratio = current.ratio,
                    targetProfile = current.taste.profile,
                    bean = savedBean,
                    dripperName = dripper?.name,
                    waterName = water?.name,
                    dose = dose
                )
            )
        }
    }

    /** Saved bean picked: reuse it. Bag info: save it, updating a saved bean with the same name. */
    private suspend fun storeBean(): CoffeeBean? {
        val info = bean
        if (info.isEmpty) return null
        info.savedId?.let { id -> savedBeans.firstOrNull { it.id == id }?.let { return it } }
        val sameName = savedBeans.firstOrNull { it.name.trim().equals(info.displayName.trim(), ignoreCase = true) }
        val fallbackRoast = when (roast) {
            RoastClass.FILTER -> "Light"
            RoastClass.OMNI -> "Medium"
            RoastClass.ESPRESSO -> "Dark"
        }
        val toSave = info.toCoffeeBean(processes, fallbackRoast, id = sameName?.id ?: 0)
        val id = withContext(Dispatchers.IO) { saveBean(toSave) }
        return toSave.copy(id = if (id > 0) id.toInt() else toSave.id)
    }

    // ------------------------------------------------------------ helpers

    private fun resetRoast() {
        roast = RoastClass.OMNI
        readsLight = false
        roastFromPhoto = false
        photoRoast = null
        roastChosen = false
        roastFailure = ""
        chosenMethod = null
        dropPlan()
        planCache.clear()
    }

    private fun dropPlan() {
        cancelPlan()
        usingReference = false
        plan = null
        planKey = null
        planFailure = ""
    }

    private fun cancelPlan() {
        planJob?.cancel()
        planJob = null
        loadingPlan = false
    }

    private fun cancelRoast() {
        roastJob?.cancel()
        roastJob = null
        readingRoast = false
    }

    private fun decode(uri: Uri): Pair<Bitmap, ByteArray>? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return@runCatching null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bitmap to out.toByteArray()
    }.getOrNull()
}
