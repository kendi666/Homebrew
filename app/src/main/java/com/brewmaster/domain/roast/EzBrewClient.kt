package com.brewmaster.domain.roast

import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.gear.Dripper
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.model.planFor
import com.brewmaster.domain.usecase.GetTechniquesUseCase
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class EzGrinderOption(
    val label: String,
    /** Id on the brew screen wheel, when this grinder is one of those. */
    val dashboardId: String? = null
)

val EZ_GRINDERS = listOf(
    EzGrinderOption("1Zpresso K-Ultra", "1zpresso_k_ultra"),
    EzGrinderOption("1Zpresso K-Pro / K-Max / K-Plus", "1zpresso_k_pro_max_plus"),
    EzGrinderOption("1Zpresso X-Ultra", "1zpresso_x_ultra"),
    EzGrinderOption("1Zpresso ZP6", "1zpresso_zp6"),
    EzGrinderOption("Comandante C40 MK4", "comandante_c40_mk4"),
    EzGrinderOption("Timemore C3", "timemore_c3"),
    EzGrinderOption("Timemore Sculptor 078"),
    EzGrinderOption("Baratza Encore", "baratza_encore"),
    EzGrinderOption("Kingrinder K6", "kingrinder_k6"),
    EzGrinderOption("Guerrero GR 64 Pro"),
    EzGrinderOption("MHW-3 Bomber Blade R3", "mhw3bomber_blade_r3")
)

/** What the photo says about the roast. */
data class RoastRead(val roast: RoastClass, val readsLight: Boolean)

data class RoastOutcome(
    val read: RoastRead?,
    /** Why the OpenAI call did not read the roast. Null when [read] is set. */
    val error: String?
)

data class LabelOutcome(
    val info: BeanInfo?,
    /** Why the label was not read. Null when [info] is set. */
    val error: String?
)

/**
 * One starting recipe for these beans. The grind is a single reference value in
 * Comandante C40 clicks; [GrindBridge] turns it into each grinder's own number.
 */
data class EzPlan(
    val roast: RoastClass,
    val readsLight: Boolean,
    val espresso: Boolean,
    val taste: EzTaste,
    val c40Clicks: Double,
    /** Empty for espresso: the brew screen only runs manual methods. */
    val methodId: String,
    val methodName: String,
    val tempMin: Int,
    val tempMax: Int,
    /** Manual: water per gram of coffee (16 = 1:16). Espresso: drink per gram (2 = 1:2). */
    val ratio: Double,
    /** Why this recipe fits these beans and the taste target. */
    val why: String,
    /** One practical tip for the taste target. */
    val tip: String,
    /** True when the on-device map was used instead of the AI. */
    val fromDevice: Boolean
)

data class EzPlanOutcome(
    val plan: EzPlan?,
    /** Why OpenAI gave no recipe. Null when [plan] came from OpenAI. */
    val error: String?
)

/**
 * Ez Brew's OpenAI calls: the roast from a bean photo, the bag label, and one
 * recipe. An sk- key calls OpenAI. A crsr_ key cannot. Do not log the key.
 */
object EzBrewClient {
    const val ESPRESSO_METHOD = "Espresso"

    private val METHOD_IDS = listOf(
        "hoffmann", "kasuya_46", "neo_kasuya_10", "matt_winton_5_pour", "rao", "osmotic",
        "hario_switch_hybrid", "ryan_wibawa", "kasuya_devils", "single_cup", "george_peng_2025",
        "selene", "bypass"
    )

    private val methods by lazy {
        GetTechniquesUseCase().invoke().filter { it.id in METHOD_IDS }.associateBy { it.id }
    }

    private val TIPS = mapOf(
        EzTaste.SWEET to "Pour in steady circles and give the bed one gentle swirl after the last pour so it extracts evenly.",
        EzTaste.CLEAN to "Pour low and slow in the centre, skip extra stirring, and rinse the paper well for a clean cup.",
        EzTaste.BALANCED to "Keep each pour even and let the bed drain almost flat before the next one.",
        EzTaste.SOUR to "Finish pouring on time and lift the dripper once the bed drains; do not chase the last drops."
    )

    // ---------------------------------------------------------------- roast photo

    fun readRoast(apiKey: String, jpeg: ByteArray): RoastOutcome {
        if (jpeg.isEmpty()) return RoastOutcome(null, "The photo could not be read.")
        val prompt = """
            Look at the coffee beans by color and surface only.
            Ignore every word, label, and printed roast name in the picture.
            Do not give an Agtron number.
            readsLight is true only when the beans look light.
            roast is espresso, omni, or filter.
            Reply with a JSON object only: {"roast":"filter","readsLight":true}
        """.trimIndent()
        val raw = OpenAiChat.request(apiKey, prompt, jpeg)
        val json = raw.json ?: return RoastOutcome(null, raw.error ?: "The OpenAI call failed.")
        val roast = roastOf(json.optString("roast"))
            ?: return RoastOutcome(null, "OpenAI replied, but the roast class was missing.")
        return RoastOutcome(RoastRead(roast, json.optBoolean("readsLight", roast == RoastClass.FILTER)), null)
    }

    // ---------------------------------------------------------------- bag label

    /** Copies what the bag says. Nothing is guessed; empty fields stay empty for the person to fill. */
    fun readLabel(apiKey: String, jpeg: ByteArray, presetNames: List<String>): LabelOutcome {
        if (jpeg.isEmpty()) return LabelOutcome(null, "The photo could not be read.")
        val presets = presetNames.joinToString(", ")
        val prompt = """
            Read this coffee bag label. Copy only what is printed. Do not guess or add anything.
            Leave a field "" when the label does not say it.
            roaster: the roaster or brand.
            name: the coffee or blend name.
            origin: country, region, farm. For a blend, list each part with its share, e.g. "70% Indonesia Aceh; 30% Colombia Anaya Farm".
            process: as printed, every part of a blend.
            variety: as printed.
            roastLevel: as printed (light, medium, dark, filter, omni, espresso). A "filter blend" or "filter roast" is filter.
            tastingNotes: as printed, comma separated.
            roastDate: yyyy-MM-dd, only when a roast date is printed. Not a best-before date.
            brewTemp: the water temperature the roaster recommends, in °C, e.g. "92" or "90-93", only when printed.
            brewRatio: the roaster's brew ratio as grams of water per gram of coffee, e.g. "16" for 1:16 or for 15 g : 240 ml, only when printed.
            processPreset: the closest of [$presets] for the coffee as a whole. For a blend, a fermented process (anaerobic, infused, co-fermented) outweighs washed. "" when unsure.
            Reply with a JSON object only:
            {"roaster":"","name":"","origin":"","process":"","variety":"","roastLevel":"","tastingNotes":"","roastDate":"","brewTemp":"","brewRatio":"","processPreset":""}
        """.trimIndent()
        val raw = OpenAiChat.request(apiKey, prompt, jpeg, maxTokens = 400, highDetail = true)
        val json = raw.json ?: return LabelOutcome(null, raw.error ?: "The OpenAI call failed.")
        fun field(name: String) = json.optString(name).trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
        val preset = field("processPreset").takeIf { name -> presetNames.any { it.equals(name, ignoreCase = true) } }.orEmpty()
        val date = field("roastDate").takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }.orEmpty()
        val info = BeanInfo(
            roaster = field("roaster"),
            name = field("name"),
            origin = field("origin"),
            process = field("process"),
            variety = field("variety"),
            roastLevel = field("roastLevel"),
            tastingNotes = field("tastingNotes"),
            roastDate = date,
            brewTemp = field("brewTemp").replace("°C", "").replace("°", "").trim(),
            brewRatio = field("brewRatio"),
            presetName = preset
        )
        if (info.isEmpty) return LabelOutcome(null, "No coffee details could be read from that photo.")
        return LabelOutcome(info, null)
    }

    // ---------------------------------------------------------------- recipe

    /**
     * One call: grind (as Comandante clicks), method, temperature, ratio, and why,
     * from the roast, the bag details and the taste target.
     */
    fun plan(
        apiKey: String,
        roast: RoastClass,
        readsLight: Boolean,
        espresso: Boolean,
        taste: EzTaste,
        bean: BeanInfo,
        preset: CoffeeProcess?,
        dripper: Dripper? = null,
        /** The water temperature the person set (often the roaster's). Null: the AI picks it. */
        fixedTemp: Int? = null
    ): EzPlanOutcome {
        val roastLine = buildString {
            append("Roast class: ${roast.name.lowercase(Locale.US)} (settled; do not change it).")
            if (readsLight) append(" The beans look light in the photo.")
        }
        val presetLine = preset?.let {
            "The app's preset for ${it.processName}: ${it.tempMin}–${it.tempMax} °C, ${it.grindRecommendation.label} grind, " +
                "1:${one(it.ratioMin)} or longer, note: ${it.extractionNote}."
        } ?: "No process preset."
        val tempLine = if (fixedTemp != null) {
            "Water temperature is fixed at $fixedTemp °C (set by the person, often the roaster's advice). " +
                "Build the grind, ratio and pours around it; tempMin and tempMax are both $fixedTemp."
        } else if (espresso) {
            "tempMin and tempMax are whole °C between 85 and 98."
        } else {
            "tempMin and tempMax are whole °C between 80 and 100, at most 2 °C apart."
        }
        val brewLines = if (espresso) {
            """
            Brew: espresso.
            methodId is "". ratio is drink weight per gram of coffee, between 1.5 and 3.
            $tempLine
            c40Clicks is usually 7–14 for espresso.
            """.trimIndent()
        } else {
            val list = METHOD_IDS.filter { Drippers.allows(dripper, it) }.mapNotNull { id ->
                methods[id]?.let { "$id (${it.name}, usually 1:${one(it.defaultRatio)}, ${it.focus})" }
            }.joinToString("; ")
            val dripperLine = dripper?.let {
                "Dripper: ${it.describe()}. Pick a method that suits it, and set the grind for its flow " +
                    "(a slower dripper wants a coarser grind than a fast cone for the same brew time)."
            } ?: "Dripper: not given; assume a fast conical dripper like a Hario V60."
            """
            Brew: manual pour-over, about 15 g of coffee.
            $dripperLine
            methodId is one of: $list.
            Choose the method from the beans, the roast, the taste target and the dripper's shape and flow.
            A brand, designer or collaborator name is never a reason to pick a method named after that person.
            ratio is grams of water per gram of coffee, between 13 and 20 (darker roasts can run longer, toward 1:18–1:20).
            $tempLine
            c40Clicks is usually 18–34 for pour-over.
            """.trimIndent()
        }
        val prompt = """
            You are a specialty-coffee brewing advisor. Give ONE starting recipe for these beans.
            $roastLine
            Beans: ${bean.describe()}
            $presetLine
            $brewLines
            ${clueLine(bean, fixedTemp)}
            Taste target: ${taste.label} — ${taste.brief}. Shape every number toward it.
            Fermented, anaerobic, infused or co-fermented coffees extract fast and turn harsh: lean cooler and coarser.
            Light, dense, washed coffees want hotter water. Use the roaster's tasting notes to judge what to protect.
            Grind: answer c40Clicks, clicks from zero on a Comandante C40 MK4 (the reference grinder).
            The app converts it to the person's grinder, so do not answer for any other grinder.
            why: one or two sentences linking the beans and the taste target to this recipe, including why this method, and, when the roaster gave a clue, whether you followed it.
            tip: one practical pouring tip for the taste target.
            Reply with a JSON object only:
            {"c40Clicks":0,"methodId":"","ratio":0,"tempMin":0,"tempMax":0,"why":"","tip":""}
        """.trimIndent()

        val raw = OpenAiChat.request(apiKey, prompt, maxTokens = 400)
        val json = raw.json ?: return EzPlanOutcome(null, raw.error ?: "The OpenAI call failed.")

        val clicks = number(json, "c40Clicks")
            ?: return EzPlanOutcome(null, "OpenAI replied without a grind.")
        val clickRange = if (espresso) 4.0..20.0 else 12.0..40.0
        if (clicks !in clickRange) {
            return EzPlanOutcome(null, "OpenAI suggested ${trim(clicks)} Comandante clicks, outside ${trim(clickRange.start)}–${trim(clickRange.endInclusive)}.")
        }

        val fallback = fallbackPlan(roast, readsLight, espresso, taste, preset, dripper, fixedTemp, bean)
        val methodId = if (espresso) "" else json.optString("methodId").trim()
            .takeIf { it in methods && Drippers.allows(dripper, it) } ?: fallback.methodId
        val methodName = if (espresso) ESPRESSO_METHOD else methods[methodId]?.name ?: fallback.methodName
        val ratioRange = if (espresso) 1.5..3.0 else 13.0..20.0
        val ratio = number(json, "ratio")?.takeIf { it in ratioRange } ?: fallback.ratio
        val tempRange = if (espresso) 85..98 else 80..100
        val (tempMin, tempMax) = fixedTemp?.let { it to it }
            ?: temps(json, tempRange)
            ?: (fallback.tempMin to fallback.tempMax)

        return EzPlanOutcome(
            EzPlan(
                roast = roast,
                readsLight = readsLight,
                espresso = espresso,
                taste = taste,
                c40Clicks = (clicks * 2).roundToInt() / 2.0,
                methodId = methodId,
                methodName = methodName,
                tempMin = tempMin,
                tempMax = tempMax,
                ratio = (ratio * 10).roundToInt() / 10.0,
                why = json.optString("why").trim().takeUnless { it.equals("null", true) }.orEmpty(),
                tip = json.optString("tip").trim().takeUnless { it.equals("null", true) }.orEmpty().ifBlank { TIPS.getValue(taste) },
                fromDevice = false
            ),
            null
        )
    }

    /** The recipe without OpenAI: roast map, process preset, and the taste target's nudges. */
    fun fallbackPlan(
        roast: RoastClass,
        readsLight: Boolean,
        espresso: Boolean,
        taste: EzTaste,
        preset: CoffeeProcess?,
        dripper: Dripper? = null,
        fixedTemp: Int? = null,
        /** Roaster's temperature and ratio, used as the starting point when there is no AI. */
        bean: BeanInfo? = null
    ): EzPlan {
        val roastPlan = planFor(roast)
        val clueTemp = bean?.suggestedTemp()
        val clueRatio = bean?.suggestedRatio()
        if (espresso) {
            val clicks = GrindBridge.referenceClicks(roastPlan.espressoGrind, espresso = true) + taste.clickShift / 2.0
            val (min, max) = espressoTemps(roast)
            val ratio = when (taste) {
                EzTaste.SWEET -> 1.8
                EzTaste.CLEAN -> 2.3
                EzTaste.BALANCED -> 2.0
                EzTaste.SOUR -> 2.2
            }
            return EzPlan(
                roast, readsLight, espresso = true, taste = taste,
                c40Clicks = clicks.coerceIn(5.0, 18.0),
                methodId = "", methodName = ESPRESSO_METHOD,
                tempMin = fixedTemp ?: (min + taste.tempShift).coerceIn(85, 98),
                tempMax = fixedTemp ?: (max + taste.tempShift).coerceIn(85, 98),
                ratio = ratio,
                why = "${roast.label} roast with the ${taste.label.lowercase(Locale.US)} target, from the app's roast map.",
                tip = "Taste and move one step at a time: finer for more sweetness, coarser if it turns bitter.",
                fromDevice = true
            )
        }
        val size = preset?.grindRecommendation ?: roastPlan.manualGrind
        val clicks = GrindBridge.referenceClicks(size, espresso = false) + taste.clickShift
        // The roaster knows their coffee: their clue beats the app's generic presets here.
        val baseMin = clueTemp ?: preset?.tempMin ?: roastPlan.tempMin
        val baseMax = clueTemp ?: preset?.tempMax ?: roastPlan.tempMax
        // The roast's usual method, unless the dripper cannot brew it.
        val methodId = roastPlan.techniqueId.takeIf { Drippers.allows(dripper, it) }
            ?: Drippers.defaultMethod(dripper)
            ?: METHOD_IDS.first { Drippers.allows(dripper, it) }
        val baseRatio = clueRatio ?: preset?.ratioMin ?: methods[methodId]?.defaultRatio ?: 16.0
        val source = listOfNotNull(
            bean?.clueText()?.let { "roaster's clue ($it)" },
            preset?.let { "${it.processName} preset" }
        ).joinToString(" and ").ifBlank { "${roast.label} roast map" }
        return EzPlan(
            roast, readsLight, espresso = false, taste = taste,
            c40Clicks = clicks.coerceIn(12.0, 40.0),
            methodId = methodId,
            methodName = methods[methodId]?.name ?: roastPlan.techniqueName,
            tempMin = fixedTemp ?: (baseMin + taste.tempShift).coerceIn(80, 100),
            tempMax = fixedTemp ?: (baseMax + taste.tempShift).coerceIn(80, 100),
            ratio = (baseRatio + taste.ratioShift).coerceIn(13.0, 20.0),
            why = "From the app's $source, nudged for the ${taste.label.lowercase(Locale.US)} target.",
            tip = TIPS.getValue(taste),
            fromDevice = true
        )
    }

    /**
     * The roaster's brewing clue, as a hint the AI weighs. A temperature the person
     * set themselves is a rule instead, so the roaster's temperature is then left out.
     */
    private fun clueLine(bean: BeanInfo, fixedTemp: Int?): String {
        val temp = bean.suggestedTemp()?.takeIf { fixedTemp == null }?.let { "water $it °C" }
        val ratio = bean.suggestedRatio()?.let { "ratio 1:${one(it)}" }
        val parts = listOfNotNull(temp, ratio)
        if (parts.isEmpty()) return "Roaster's brewing clue: none."
        return "Roaster's brewing clue (a hint, not a rule): ${parts.joinToString(", ")}. " +
            "Follow it when it suits these beans, the roast, the dripper and the taste target; " +
            "if your analysis says otherwise, change it and say so in why."
    }

    /** Starting espresso temperatures per roast class. Darker roasts extract more easily. */
    fun espressoTemps(roast: RoastClass): Pair<Int, Int> = when (roast) {
        RoastClass.ESPRESSO -> 89 to 92
        RoastClass.OMNI -> 91 to 93
        RoastClass.FILTER -> 93 to 95
    }

    private fun temps(json: JSONObject, allowed: IntRange): Pair<Int, Int>? {
        val first = number(json, "tempMin") ?: return null
        val second = number(json, "tempMax") ?: return null
        val a = first.roundToInt()
        val b = second.roundToInt()
        if (a !in allowed || b !in allowed) return null
        return minOf(a, b) to maxOf(a, b)
    }

    /** A number field, whether it came back as 24, 24.5, "24", "24,5" or "about 24". */
    private fun number(json: JSONObject, name: String): Double? {
        val direct = json.optDouble(name, Double.NaN)
        if (!direct.isNaN()) return direct
        val match = Regex("""\d+(?:[.,]\d+)?""").find(json.optString(name)) ?: return null
        return match.value.replace(',', '.').toDoubleOrNull()
    }

    private fun one(value: Double): String = String.format(Locale.US, "%.1f", value)

    private fun trim(value: Double): String =
        if (abs(value - value.roundToInt()) < 1e-6) value.roundToInt().toString()
        else String.format(Locale.US, "%.1f", value)

    private fun roastOf(raw: String): RoastClass? = when (raw.trim().lowercase(Locale.US)) {
        "espresso" -> RoastClass.ESPRESSO
        "omni" -> RoastClass.OMNI
        "filter" -> RoastClass.FILTER
        else -> null
    }
}
