package com.brewmaster.domain.roast

import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.coach.BrewFeedbackClient
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.gear.BrewStyle
import com.brewmaster.domain.gear.Dripper
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.gear.Water
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.domain.model.GrindSize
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
    // Converted with the X54 profile in Grind Convert (two brew anchors against the Comandante).
    EzGrinderOption("Mahlkönig X54"),
    EzGrinderOption("Mahlkönig X64 SD"),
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
    val fromDevice: Boolean,
    /** True when this is a brew from the journal, repeated as it was. */
    val fromJournal: Boolean = false
)

data class EzPlanOutcome(
    val plan: EzPlan?,
    /** Why OpenAI gave no recipe. Null when [plan] came from OpenAI. */
    val error: String?
)

/** A method the person can pick at the recipe step, with what the AI is told about it. */
data class MethodChoice(
    val id: String,
    val name: String,
    val focus: String,
    val defaultRatio: Double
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

    /** The methods this dripper and brew style can run, in the app's order. */
    fun methodOptions(dripper: Dripper?, style: BrewStyle?): List<MethodChoice> =
        METHOD_IDS.filter { Drippers.allows(dripper, it, style) }.mapNotNull { id ->
            methods[id]?.let { MethodChoice(id, it.name, it.focus, it.defaultRatio) }
        }

    fun methodName(id: String?): String? = id?.let { methods[it]?.name }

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
        fixedTemp: Int? = null,
        /** Percolation or immersion, chosen after the dripper. Null: either. */
        style: BrewStyle? = null,
        water: Water? = null,
        /**
         * A method the person picked at the recipe step. The AI then refits grind,
         * ratio, temperature and the tip to that method instead of choosing one.
         */
        preferredMethodId: String? = null,
        /** Coffee dose in g. */
        dose: Double = 15.0,
        /** Earlier journal brews of these beans, newest first, and the one that tasted balanced. */
        history: List<BrewLog> = emptyList(),
        reference: BrewLog? = null,
        techniqueNames: Map<String, String> = emptyMap()
    ): EzPlanOutcome {
        val preferred = preferredMethodId
            ?.takeIf { !espresso && it in methods && Drippers.allows(dripper, it, style) }
            ?.let { methods.getValue(it) }
        val roastPlan = planFor(roast)

        // ---- facts: what is known, one line each, nothing decided here
        val facts = buildList {
            add("Beans: ${bean.describe()}")
            add(
                "Roast class: ${roast.name.lowercase(Locale.US)} (settled; do not change it)" +
                    (if (readsLight) "; the beans look light in the photo." else ".")
            )
            add(
                preset?.let {
                    "Process preset (app): ${it.processName} → ${it.tempMin}–${it.tempMax} °C, ${it.grindRecommendation.label} grind, " +
                        "ratio 1:${one(it.ratioMin)} or longer. Note: ${it.extractionNote}."
                } ?: "Process preset (app): none matched."
            )
            add("App baseline for this roast class: ${roastPlan.tempMin}–${roastPlan.tempMax} °C, ${roastPlan.manualGrind.label} grind for pour-over.")
            add(clueLine(bean, fixedTemp))
            add(journalLines(history, reference, techniqueNames))
            add(waterLine(water))
            if (espresso) {
                add("Brew: espresso, dose ${one(dose)} g.")
            } else {
                add(
                    "Brew: manual pour-over, dose ${one(dose)} g." +
                        (dripper?.doseWarning(dose)?.let { " $it" } ?: "")
                )
                add(dripper?.let { "Dripper: ${it.describe()}." } ?: "Dripper: not given; assume a fast conical dripper like a Hario V60.")
                add(style?.let { "Brew style: ${it.label} (${it.brief})." } ?: "Brew style: either percolation or immersion.")
            }
            add("Taste target: ${taste.label} — ${taste.brief}.")
        }

        // ---- hard rules: ranges, anchors, and what the person fixed
        val bands = GrindSize.entries.joinToString(", ") { size ->
            "${size.label} ≈ ${trim(GrindBridge.referenceClicks(size, espresso))}"
        }
        val tempRule = when {
            fixedTemp != null -> "Temperature is FIXED by the person at $fixedTemp °C: tempMin and tempMax are both $fixedTemp."
            espresso -> "tempMin and tempMax: whole °C, 85–98."
            else -> "tempMin and tempMax: whole °C, 80–100, at most 2 °C apart."
        }
        val methodRule = when {
            espresso -> "methodId is \"\" (espresso has no pour-over method)."
            preferred != null ->
                "methodId must be exactly \"${preferred.id}\" (${preferred.name}; the person chose it; do not pick another). " +
                    "It is designed for a ${preferred.defaultGrind.label} grind (≈ ${trim(GrindBridge.referenceClicks(preferred.defaultGrind, false))} clicks), " +
                    "ratio about 1:${one(preferred.defaultRatio)}, finishing in about ${clock(preferred.totalBrewTimeSec)}."
            else -> {
                val list = METHOD_IDS.filter { Drippers.allows(dripper, it, style) }.mapNotNull { id ->
                    methods[id]?.let {
                        "$id = ${it.name}: 1:${one(it.defaultRatio)}, ${it.defaultGrind.label} grind ≈ ${trim(GrindBridge.referenceClicks(it.defaultGrind, false))} clicks, " +
                            "about ${clock(it.totalBrewTimeSec)}, ${it.focus}"
                    }
                }
                "methodId is one of:\n" + list.joinToString("\n") { "  - $it" }
            }
        }
        val rules = buildList {
            add(methodRule)
            add(
                "c40Clicks: the grind as clicks from zero on a Comandante C40 MK4 (the app converts it to the person's grinder; " +
                    "never answer for another grinder). Grind bands on the C40: $bands. " +
                    (if (espresso) "Espresso usually 7–14." else "Pour-over usually 18–34.")
            )
            add(
                if (espresso) "ratio: drink weight per gram of coffee, 1.5–3."
                else "ratio: grams of water per gram of coffee, 13–20; darker or more soluble coffees run longer, toward 1:17–1:20."
            )
            add(tempRule)
            if (!espresso) {
                add(
                    "Consistency: the grind must bring this method to about its finishing time on this dripper at this dose. " +
                        "A finer grind, a slower dripper or a bigger dose each make the brew longer; keep the three in balance."
                )
            }
        }

        // ---- how to decide, in order; the first that applies wins when they disagree
        val priority = buildList {
            add("1. Anything the person fixed (temperature, method) is final.")
            add(
                "2. A journal reference brew is the starting point: keep its numbers, and move only what the current dripper, " +
                    "style, water, dose, taste target or a picked method changes. Other journal brews say what to move away from."
            )
            add("3. The roaster's clue (temperature, ratio) beats the app's preset when they disagree, unless the journal says it did not work.")
            add("4. The process preset and the roast class set the envelope: temperature range, grind band, ratio floor. Stay inside it.")
            add(
                "5. The method sets the starting grind, ratio and time (its usual values above); " +
                    "then the dripper's flow and the dose adjust the grind: faster dripper or bigger dose → a little coarser; slower or smaller → a little finer."
            )
            add(
                "6. The taste target nudges inside the envelope, never past it: at most ±1–2 °C, ±1–3 clicks, ±0.5–1 ratio point. " +
                    "Sweeter → a touch finer, warmer, shorter ratio; Clean → a touch coarser, gentle pours, longer ratio; " +
                    "Brighter → coarser, cooler, longer; Balanced → the envelope's middle."
            )
            add(
                "7. Coffee character: fermented, anaerobic, infused or co-fermented lots extract fast and turn harsh → the cooler, coarser end of the envelope. " +
                    "Light, dense, washed lots → the hotter end. Very soft water → a touch hotter or finer; hard water → a touch cooler."
            )
            if (bean.tastingNotes.isNotBlank()) {
                add(
                    "8. Aim the cup at the roaster's notes (${bean.tastingNotes}): bright fruit and florals are lost first to over-extraction, " +
                        "sweetness and body to under-extraction; protect whichever this coffee's notes lean on."
                )
            }
        }

        val prompt = buildString {
            appendLine("You are a specialty-coffee brewing advisor. Give ONE starting recipe for the brew below.")
            appendLine("Work from the facts, obey the hard rules, and decide in the priority order. Do not invent facts that are not given.")
            appendLine()
            appendLine("FACTS")
            facts.forEach { appendLine("- $it") }
            appendLine()
            appendLine("HARD RULES")
            rules.forEach { appendLine("- $it") }
            appendLine()
            appendLine("HOW TO DECIDE (in this order; an earlier item wins when two disagree)")
            priority.forEach { appendLine(it) }
            appendLine()
            appendLine("OUTPUT")
            appendLine(
                "why: two or three short sentences naming the facts that set each number (process, roast, dripper, water, dose, taste target, " +
                    "journal or roaster's clue), why this method" + (if (preferred != null) " and what you changed for the person's pick" else "") +
                    (if (bean.clueText() != null) ", and whether you followed the roaster's clue" else "") + "."
            )
            appendLine("tip: one practical pouring tip for this method and taste target, one sentence.")
            appendLine("Reply with a JSON object only:")
            append("""{"c40Clicks":0,"methodId":"","ratio":0,"tempMin":0,"tempMax":0,"why":"","tip":""}""")
        }

        val raw = OpenAiChat.request(apiKey, prompt, maxTokens = 500)
        val json = raw.json ?: return EzPlanOutcome(null, raw.error ?: "The OpenAI call failed.")

        val clicks = number(json, "c40Clicks")
            ?: return EzPlanOutcome(null, "OpenAI replied without a grind.")
        val clickRange = if (espresso) 4.0..20.0 else 12.0..40.0
        if (clicks !in clickRange) {
            return EzPlanOutcome(null, "OpenAI suggested ${trim(clicks)} Comandante clicks, outside ${trim(clickRange.start)}–${trim(clickRange.endInclusive)}.")
        }

        val fallback = fallbackPlan(roast, readsLight, espresso, taste, preset, dripper, fixedTemp, bean, style, water, preferred?.id)
        val methodId = when {
            espresso -> ""
            // The person's pick is binding, whatever the AI wrote in methodId.
            preferred != null -> preferred.id
            else -> json.optString("methodId").trim()
                .takeIf { it in methods && Drippers.allows(dripper, it, style) } ?: fallback.methodId
        }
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
        bean: BeanInfo? = null,
        style: BrewStyle? = null,
        water: Water? = null,
        preferredMethodId: String? = null
    ): EzPlan {
        // Water: very soft water extracts flat, hard water mutes acidity. Only nudges a temperature the AI would pick.
        val high = water?.ppmHigh
        val low = water?.ppmLow
        val waterShift = when {
            fixedTemp != null -> 0
            high != null && high < 30 -> 1
            low != null && low > 250 -> -1
            else -> 0
        }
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
        // The person's pick first; else the roast's usual method, unless the dripper cannot brew it.
        val chosen = preferredMethodId?.takeIf { it in methods && Drippers.allows(dripper, it, style) }
        val methodId = chosen
            ?: roastPlan.techniqueId.takeIf { Drippers.allows(dripper, it, style) }
            ?: Drippers.defaultMethod(dripper, style)?.takeIf { Drippers.allows(dripper, it, style) }
            ?: METHOD_IDS.firstOrNull { Drippers.allows(dripper, it, style) }
            ?: roastPlan.techniqueId
        val method = methods[methodId]
        // A chosen method brings its own grind and ratio (a coarse 4:6 at 1:15, a finer Hoffmann at 1:16.7).
        val size = if (chosen != null && method != null) method.defaultGrind else preset?.grindRecommendation ?: roastPlan.manualGrind
        val clicks = GrindBridge.referenceClicks(size, espresso = false) + taste.clickShift
        // The roaster knows their coffee: their clue beats the app's generic presets here.
        val baseMin = clueTemp ?: preset?.tempMin ?: roastPlan.tempMin
        val baseMax = clueTemp ?: preset?.tempMax ?: roastPlan.tempMax
        val baseRatio = if (chosen != null && method != null) method.defaultRatio else clueRatio ?: preset?.ratioMin ?: method?.defaultRatio ?: 16.0
        val source = listOfNotNull(
            chosen?.let { "${method?.name ?: it} defaults" },
            bean?.clueText()?.takeIf { chosen == null }?.let { "roaster's clue ($it)" },
            preset?.let { "${it.processName} preset" }
        ).joinToString(" and ").ifBlank { "${roast.label} roast map" }
        return EzPlan(
            roast, readsLight, espresso = false, taste = taste,
            c40Clicks = clicks.coerceIn(12.0, 40.0),
            methodId = methodId,
            methodName = methods[methodId]?.name ?: roastPlan.techniqueName,
            tempMin = fixedTemp ?: (baseMin + taste.tempShift + waterShift).coerceIn(80, 100),
            tempMax = fixedTemp ?: (baseMax + taste.tempShift + waterShift).coerceIn(80, 100),
            ratio = (baseRatio + taste.ratioShift).coerceIn(13.0, 20.0),
            why = "From the app's $source, nudged for the ${taste.label.lowercase(Locale.US)} target.",
            tip = TIPS.getValue(taste),
            fromDevice = true
        )
    }

    /**
     * What the journal knows about these beans. A balanced brew is the starting
     * point; other brews say what not to repeat. Up to three, newest first.
     */
    private fun journalLines(history: List<BrewLog>, reference: BrewLog?, names: Map<String, String>): String {
        fun line(log: BrewLog) = BrewFeedbackClient.describeBrew(log, names[log.techniqueId] ?: log.techniqueId)
        val others = history.filter { it.id != reference?.id }.take(3)
        if (reference == null && others.isEmpty()) return "Journal: no earlier brews of these beans."
        return buildString {
            if (reference != null) {
                appendLine("Journal: a brew of these beans that the person rated balanced (the reference): ${line(reference)}.")
                appendLine(
                    "Start from the reference: keep its method, grind, temperature and ratio unless the dripper, brew style, " +
                        "water, dose or taste target differ from then, or the person picked another method; move only what " +
                        "those differences call for, and say in why what you kept and what you moved."
                )
            }
            if (others.isNotEmpty()) {
                appendLine("Other journal brews of these beans, newest first:")
                others.forEach { appendLine("- ${line(it)}") }
                append("Learn from them: do not repeat a recipe that tasted bitter, sour, weak or strong; move away from it.")
            }
        }.trim()
    }

    /**
     * A journal brew repeated as it was, on whatever grinder is chosen now. Null when
     * the brew's method is not one Ez Brew runs or the dripper/style cannot brew it.
     */
    fun planFromReference(
        reference: BrewLog,
        roast: RoastClass,
        readsLight: Boolean,
        taste: EzTaste,
        dripper: Dripper?,
        style: BrewStyle?
    ): EzPlan? {
        val method = methods[reference.techniqueId] ?: return null
        if (!Drippers.allows(dripper, method.id, style)) return null
        val clicks = GrindBridge.toC40(reference.grinderName, reference.grinderSetting)
            ?: GrindBridge.referenceClicks(reference.grindSize, espresso = false)
        val temp = reference.tempUsed?.coerceIn(80, 100)
        val plan = planFor(roast)
        val when_ = java.text.SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(java.util.Date(reference.createdAt))
        val taste_ = reference.notes?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        return EzPlan(
            roast = roast,
            readsLight = readsLight,
            espresso = false,
            taste = taste,
            c40Clicks = clicks.coerceIn(12.0, 40.0),
            methodId = method.id,
            methodName = method.name,
            tempMin = temp ?: plan.tempMin,
            tempMax = temp ?: plan.tempMax,
            ratio = reference.ratio.coerceIn(13.0, 20.0),
            why = "Your reference brew of $when_: ★${reference.rating}" +
                (if (taste_.isNotBlank()) ", \"$taste_\"" else "") +
                (reference.grinderSetting?.let { " on ${reference.grinderName ?: "your grinder"} $it" } ?: "") +
                ". Repeated as it was; the grind is converted to the grinder chosen now.",
            tip = "Repeat it exactly. Change one thing only if the cup asks for it.",
            fromDevice = false,
            fromJournal = true
        )
    }

    private fun waterLine(water: Water?): String =
        water?.let { "Brew water: ${it.describe()}. Take it into account for temperature, grind and ratio." }
            ?: "Brew water: not given."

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

    private fun clock(sec: Int): String = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)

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
