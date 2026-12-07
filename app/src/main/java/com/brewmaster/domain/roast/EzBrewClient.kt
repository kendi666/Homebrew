package com.brewmaster.domain.roast

import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.Grinder
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.model.planFor
import com.brewmaster.domain.usecase.GetGrindConversionProfilesUseCase
import com.brewmaster.domain.usecase.GetGrindersUseCase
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

data class EzOutcome(
    val advice: EzBrewAdvice?,
    /** Why the OpenAI call did not produce advice. Null when [advice] came from OpenAI. */
    val error: String?
)

data class EzBrewAdvice(
    val roast: RoastClass,
    val readsLight: Boolean,
    /** What the person reads, with the unit (e.g. "8.2 dial (82 clicks)"). */
    val grindSetting: String,
    /**
     * The number for the brew screen's dial wheel, already checked against that
     * wheel's labels. Null for espresso and for grinders that are not on the wheel.
     */
    val dashboardDial: String?,
    /** Empty for espresso: the brew screen only runs manual methods. */
    val methodId: String,
    val methodName: String,
    val tempMin: Int,
    val tempMax: Int,
    val espresso: Boolean,
    /** True when the on-device map was used instead of the AI. */
    val fromDevice: Boolean
)

/**
 * An sk- key calls OpenAI. A crsr_ key cannot. Do not log the key.
 */
object EzBrewClient {
    const val ESPRESSO_METHOD = "Espresso"

    private val METHODS = mapOf(
        "hoffmann" to "James Hoffmann",
        "kasuya_46" to "Kasuya 4:6",
        "neo_kasuya_10" to "Neo Kasuya 10",
        "matt_winton_5_pour" to "Winton 5 Pour",
        "rao" to "Scott Rao",
        "osmotic" to "Osmotic Flow",
        "hario_switch_hybrid" to "Hario Switch Hybrid",
        "ryan_wibawa" to "Ryan Wibawa",
        "kasuya_devils" to "Devil's Recipe",
        "single_cup" to "Single Cup",
        "george_peng_2025" to "George Peng 2025",
        "selene" to "Selene",
        "bypass" to "Bypass"
    )

    // ---------------------------------------------------------------- roast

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

    // ---------------------------------------------------------------- advice

    /**
     * Grind, method and temperature for a roast that is already settled (from the
     * photo or chosen by the person). Text only: the photo was read once already,
     * so the roast cannot change between steps and the image is not paid for twice.
     */
    fun advise(
        apiKey: String,
        roast: RoastClass,
        readsLight: Boolean,
        manual: Boolean,
        option: EzGrinderOption
    ): EzOutcome {
        val scale = scaleFor(option, manual)
        val roastLine = buildString {
            append("Roast class: ${roast.name.lowercase(Locale.US)}. This is settled; do not change it.")
            if (readsLight) append(" The beans look light.")
        }
        val methodLines = if (manual) {
            """
            Brew choice: manual pour-over.
            methodId must be one of: ${METHODS.keys.joinToString(", ")}.
            If the beans look light, prefer a method suited to light roasts.
            tempMin and tempMax are whole °C kettle temperatures between 80 and 100.
            """.trimIndent()
        } else {
            """
            Brew choice: espresso.
            methodId is "".
            tempMin and tempMax are whole °C brew temperatures between 85 and 98.
            """.trimIndent()
        }
        val prompt = """
            You are a coffee brewing advisor.
            $roastLine
            $methodLines
            Selected grinder: ${option.label}.
            ${scale.hint}
            grindSetting is one number only, no range and no words. grindUnit is the unit word.
            Do not reuse a number from another grinder.
            Reply with a JSON object only, no sample values:
            {"grindSetting":"","grindUnit":"","methodId":"","tempMin":0,"tempMax":0}
        """.trimIndent()

        val raw = OpenAiChat.request(apiKey, prompt)
        val json = raw.json ?: return EzOutcome(null, raw.error ?: "The OpenAI call failed.")

        val number = parseNumber(json.optString("grindSetting"))
            ?: return EzOutcome(null, "OpenAI replied without a grind setting for ${option.label}.")
        val grind = scale.fit(number)
            ?: return EzOutcome(
                null,
                "OpenAI suggested ${trimNumber(number)} for ${option.label}, which is outside ${scale.rangeText}."
            )

        val plan = planFor(roast)
        val methodId: String
        val methodName: String
        if (manual) {
            methodId = json.optString("methodId").trim().takeIf { it in METHODS } ?: plan.techniqueId
            methodName = METHODS[methodId] ?: plan.techniqueName
        } else {
            methodId = ""
            methodName = ESPRESSO_METHOD
        }
        val (tempMin, tempMax) = temps(json, roast, manual)

        return EzOutcome(
            EzBrewAdvice(
                roast = roast,
                readsLight = readsLight,
                grindSetting = grind.display,
                dashboardDial = grind.wheelLabel,
                methodId = methodId,
                methodName = methodName,
                tempMin = tempMin,
                tempMax = tempMax,
                espresso = !manual,
                fromDevice = false
            ),
            null
        )
    }

    fun fallback(roast: RoastClass, readsLight: Boolean, manual: Boolean, option: EzGrinderOption): EzBrewAdvice {
        val plan = planFor(roast)
        val grind = if (manual) plan.manualGrind else plan.espressoGrind
        val dashboard = dashboardGrinder(option)
        val wheel = if (manual && dashboard != null) wheelDialFor(dashboard, grind) else null
        val shown = if (wheel != null && dashboard != null) {
            displayFor(dashboard, wheel.toDouble())
        } else {
            fallbackDial(option.label, grind)
        }
        val (tempMin, tempMax) = if (manual) plan.tempMin to plan.tempMax else espressoTemps(roast)
        return EzBrewAdvice(
            roast = roast,
            readsLight = readsLight,
            grindSetting = shown,
            dashboardDial = wheel,
            methodId = if (manual) plan.techniqueId else "",
            methodName = if (manual) plan.techniqueName else ESPRESSO_METHOD,
            tempMin = tempMin,
            tempMax = tempMax,
            espresso = !manual,
            fromDevice = true
        )
    }

    /**
     * Grind category for a grinder that is not on the wheel, from its own setting.
     * Sculptor 078 uses the same 25 µm per step as the rest of Ez Brew. Null when unknown.
     */
    fun grindSizeOffWheel(option: EzGrinderOption?, setting: String): GrindSize? {
        option ?: return null
        val compact = option.label.lowercase(Locale.US).replace(" ", "")
        if (!(compact.contains("sculptor") && compact.contains("078"))) return null
        val steps = parseNumber(setting) ?: return null
        val microns = steps * 25.0
        return GrindSize.entries.minBy { abs(it.microns - microns) }
    }

    /** Starting espresso temperatures per roast class. Darker roasts extract more easily. */
    fun espressoTemps(roast: RoastClass): Pair<Int, Int> = when (roast) {
        RoastClass.ESPRESSO -> 89 to 92
        RoastClass.OMNI -> 91 to 93
        RoastClass.FILTER -> 93 to 95
    }

    private fun temps(json: JSONObject, roast: RoastClass, manual: Boolean): Pair<Int, Int> {
        val allowed = if (manual) 80..100 else 85..98
        val first = json.optDouble("tempMin", Double.NaN)
        val second = json.optDouble("tempMax", Double.NaN)
        if (first.isNaN() || second.isNaN()) return defaultTemps(roast, manual)
        val a = first.roundToInt()
        val b = second.roundToInt()
        if (a !in allowed || b !in allowed) return defaultTemps(roast, manual)
        return minOf(a, b) to maxOf(a, b)
    }

    private fun defaultTemps(roast: RoastClass, manual: Boolean): Pair<Int, Int> =
        if (manual) planFor(roast).tempMin to planFor(roast).tempMax else espressoTemps(roast)

    // ---------------------------------------------------------------- grinder scales

    private class FittedGrind(val display: String, val wheelLabel: String?)

    private class Scale(
        val hint: String,
        val rangeText: String,
        val fit: (Double) -> FittedGrind?
    )

    private fun dashboardGrinder(option: EzGrinderOption): Grinder? =
        option.dashboardId?.let { id -> GetGrindersUseCase().invoke().find { it.id == id } }

    /** The unit word for the number on the brew screen wheel. */
    private fun wheelUnit(grinder: Grinder): String =
        if (grinder.dialStep < 1.0) "dial" else grinder.unitLabel

    private fun displayFor(grinder: Grinder, dial: Double): String {
        val label = grinder.formatDial(dial)
        return if (grinder.dialClickFactor != 1.0) {
            "$label ${wheelUnit(grinder)} (${grinder.dialToClicks(dial)} ${grinder.unitLabel})"
        } else {
            "$label ${wheelUnit(grinder)}"
        }
    }

    private fun scaleFor(option: EzGrinderOption, manual: Boolean): Scale {
        val grinder = dashboardGrinder(option)
        if (grinder != null) return wheelScale(grinder, manual)
        val compact = option.label.lowercase(Locale.US).replace(" ", "")
        return when {
            compact.contains("sculptor") && compact.contains("078") -> freeScale(
                hint = "Timemore Sculptor 078 moves the burrs about 25 µm per step. grindUnit is steps. " +
                    "Choose the step from the roast and the brew choice.",
                unit = "steps",
                max = 80.0
            )
            compact.contains("guerrero") -> freeScale(
                hint = "Guerrero GR 64 Pro uses its own dial number. grindUnit is dial.",
                unit = "dial",
                max = 100.0
            )
            else -> freeScale(
                hint = "Use this grinder's own dial, clicks, or steps. grindUnit names that unit. Do not answer in microns.",
                unit = "",
                max = 200.0
            )
        }
    }

    /**
     * A grinder that is on the brew screen. Manual answers must land on the
     * pour-over wheel; espresso answers only need to be a real setting.
     * A reply off by a factor of ten (85 clicks for an 8.5 dial, 4.2 for 42 clicks)
     * is moved onto the wheel's scale instead of being thrown away.
     */
    private fun wheelScale(grinder: Grinder, manual: Boolean): Scale {
        val unit = wheelUnit(grinder)
        val step = grinder.dialStep.coerceAtLeast(0.05)
        val filterMin = grinder.filterDialMin ?: grinder.filterDialLabels().firstOrNull()?.toDoubleOrNull() ?: 0.0
        val filterMax = grinder.filterDialMax ?: grinder.filterDialLabels().lastOrNull()?.toDoubleOrNull()
            ?: grinder.clicksToDial(grinder.maxUnits)
        // Espresso is finer than the pour-over wheel, but some grinders overlap (K6), so only cap at its top.
        val min = if (manual) filterMin else step
        val max = filterMax
        val stepText = trimNumber(step)
        val clickNote = if (grinder.dialClickFactor != 1.0) {
            " One dial number is ${trimNumber(grinder.dialClickFactor)} ${grinder.unitLabel}; answer the dial number, not ${grinder.unitLabel}."
        } else {
            " Count ${grinder.unitLabel} from zero (burrs closed)."
        }
        val hint = if (manual) {
            "${grinder.name}: answer in $unit.$clickNote Pour-over settings on this grinder run " +
                "${trimNumber(min)} to ${trimNumber(max)} in steps of $stepText. Pick a value in that range."
        } else {
            "${grinder.name}: answer an espresso setting in $unit.$clickNote It must be finer than the " +
                "pour-over range (${trimNumber(filterMin)} to ${trimNumber(filterMax)}), in steps of $stepText."
        }
        val rangeText = "${trimNumber(min)}–${trimNumber(max)} $unit"
        return Scale(hint, rangeText, fit@{ value ->
            val hit = listOf(value, value * 10, value / 10)
                .firstOrNull { it > 0.0 && it >= min - 1e-6 && it <= max + 1e-6 }
                ?: return@fit null
            val rounded = (hit / step).roundToInt() * step
            val label = grinder.formatDial(rounded)
            val wheel = if (manual) label.takeIf { it in grinder.filterDialLabels() } else null
            if (manual && wheel == null) return@fit null
            FittedGrind(displayFor(grinder, rounded), wheel)
        })
    }

    private fun freeScale(hint: String, unit: String, max: Double): Scale {
        val rangeText = "0–${trimNumber(max)} ${unit.ifBlank { "units" }}"
        return Scale(hint, rangeText, fit@{ value ->
            if (value <= 0.0 || value > max) null
            else FittedGrind(listOf(trimNumber(value), unit).filter { it.isNotBlank() }.joinToString(" "), null)
        })
    }

    /** Same dial the brew screen picks for [size]: the middle of its band, on the wheel. */
    private fun wheelDialFor(grinder: Grinder, size: GrindSize): String? {
        val band = grinder.dialBands.firstOrNull { it.size == size }
        val dial = if (band != null) (band.from + band.to) / 2 else grinder.clicksToDial(grinder.unitsForMicrons(size.microns))
        val step = grinder.dialStep.coerceAtLeast(0.05)
        val label = grinder.formatDial((dial / step).roundToInt() * step)
        return label.takeIf { it in grinder.filterDialLabels() }
    }

    private fun fallbackDial(grinder: String, grind: GrindSize): String {
        val compact = grinder.lowercase(Locale.US).replace(" ", "")
        if (compact.contains("sculptor") && compact.contains("078")) {
            val steps = (grind.microns / 25.0).roundToInt().coerceAtLeast(1)
            return "$steps steps"
        }
        val profiles = GetGrindConversionProfilesUseCase().invoke()
        val profile = profiles.maxByOrNull { score(it.brand, it.name, compact) }
        if (profile != null && score(profile.brand, profile.name, compact) > 0) {
            val dial = profile.formatDial(profile.micronToDial(grind.microns.toDouble()))
            return "$dial ${profile.unitLabel}"
        }
        return "${grind.label} ${grind.microns}μm"
    }

    private fun score(brand: String, name: String, compact: String): Int {
        var score = 0
        val brandKey = brand.lowercase(Locale.US).replace(" ", "")
        if (brandKey.length > 2 && brandKey in compact) score += 2
        name.lowercase(Locale.US).split(' ', '/', '-').forEach { part ->
            val key = part.replace(" ", "")
            if (key.length >= 3 && key in compact) score += 3
        }
        return score
    }

    /** First number in the text. "8,2", "about 24", "8.0-8.5" → 8.2, 24, 8.0. */
    private fun parseNumber(text: String): Double? {
        val match = Regex("""\d+(?:[.,]\d+)?""").find(text) ?: return null
        return match.value.replace(',', '.').toDoubleOrNull()
    }

    private fun trimNumber(value: Double): String =
        if (abs(value - value.roundToInt()) < 1e-6) value.roundToInt().toString()
        else String.format(Locale.US, "%.1f", value)

    private fun roastOf(raw: String): RoastClass? = when (raw.trim().lowercase(Locale.US)) {
        "espresso" -> RoastClass.ESPRESSO
        "omni" -> RoastClass.OMNI
        "filter" -> RoastClass.FILTER
        else -> null
    }
}
