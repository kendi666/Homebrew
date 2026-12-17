package com.brewmaster.domain.roast

import com.brewmaster.domain.model.GrindConversionProfile
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.Grinder
import com.brewmaster.domain.usecase.GetGrindConversionProfilesUseCase
import com.brewmaster.domain.usecase.GetGrindersUseCase
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** A grind on one grinder, worked out from the reference grind. */
data class EzGrind(
    /** What the person sets, with the unit ("6.7 dial (67 clicks)", "9.5 dial"). */
    val display: String,
    /** The label for the brew screen's pour-over wheel. Null for espresso, off-wheel grinders, or a value off the wheel. */
    val wheelLabel: String?,
    /** Grind category the brew screen shows for this setting. */
    val grindSize: GrindSize,
    /** A caveat worth showing (approximate scale, past the end of the range). */
    val note: String?
)

/**
 * Ez Brew asks OpenAI for ONE grind per bean, in Comandante C40 MK4 clicks (the
 * reference most published recipes use), then converts it here. Every grinder gets
 * the same grind, switching grinders never asks again, and the numbers agree with
 * Grind Convert because they use the same bridge (C40: 30 per click).
 *
 * Order: a Grind Convert profile when the grinder has one; otherwise the brew
 * screen's own burr-travel model. Sculptor 078 uses Timemore's own dial chart.
 */
object GrindBridge {
    const val REFERENCE = "Comandante C40 MK4"
    private const val C40_PER_CLICK = 30.0

    /** Brew-screen grinder id → Grind Convert profile id. K-Pro has no profile; it reads close to K-Ultra. */
    private val PROFILE_FOR = mapOf(
        "1zpresso_k_ultra" to "1zpresso_k_ultra",
        "1zpresso_k_pro_max_plus" to "1zpresso_k_ultra",
        "1zpresso_zp6" to "1zpresso_zp6",
        "comandante_c40_mk4" to "comandante_c40",
        "timemore_c3" to "timemore_c3"
    )

    /** Grind Convert profile unit → brew-screen wheel unit (ZP6 dial 4.3 is 43 clicks on the wheel). */
    private val PROFILE_TO_WHEEL = mapOf("1zpresso_zp6" to 10.0)

    fun convert(c40Clicks: Double, option: EzGrinderOption, espresso: Boolean): EzGrind {
        val bridge = c40Clicks * C40_PER_CLICK
        val reference = referenceSize(c40Clicks, espresso)
        val wheel = option.dashboardId?.let { id -> GetGrindersUseCase().invoke().find { it.id == id } }
        val compact = option.label.lowercase(Locale.US).replace(" ", "")

        val profile = profileFor(option, compact)
        if (profile != null) {
            val raw = (bridge - profile.intercept) / profile.slope
            val clamped = raw.coerceIn(profile.dialMin, profile.dialMax)
            val dial = GrindConversionProfile.roundToStep(clamped, profile.dialStep)
            val edge = if (abs(raw - clamped) > profile.dialStep) {
                "That is past the end of this grinder's range; this is its closest setting."
            } else {
                null
            }
            val proxy = if (option.dashboardId == "1zpresso_k_pro_max_plus") {
                "Read on the K-Ultra scale; K-Pro burrs are close but not the same."
            } else {
                null
            }
            val note = listOfNotNull(edge, proxy).joinToString(" ").ifBlank { null }
            if (wheel != null) {
                val factor = PROFILE_TO_WHEEL[profile.id] ?: 1.0
                val extra = if (factor != 1.0) " (dial ${profile.formatDial(dial)})" else ""
                return onWheel(wheel, dial * factor, espresso, reference, note, extra)
            }
            return EzGrind("${profile.formatDial(dial)} ${profile.unitLabel}", null, reference, note)
        }

        if (wheel != null) {
            val units = (bridge - wheel.zeroOffsetMicrons) / wheel.micronsPerUnit
            val dial = wheel.clicksToDial(units.roundToInt().coerceIn(0, wheel.maxUnits))
            return onWheel(wheel, dial, espresso, reference, "Approximate: from this grinder's burr travel per ${wheel.unitLabel.removeSuffix("s")}.", "")
        }

        return EzGrind(
            display = "≈ ${trim(c40Clicks)} clicks on a $REFERENCE",
            wheelLabel = null,
            grindSize = reference,
            note = "No conversion for this grinder yet; use the Comandante number as a reference."
        )
    }

    /** The Ez Brew grinder a saved name refers to ("1Zpresso K-Ultra", "timemore sculptor 078"). */
    fun optionFor(name: String?): EzGrinderOption? {
        val key = name?.lowercase(Locale.US)?.replace(" ", "")?.takeIf { it.isNotBlank() } ?: return null
        return EZ_GRINDERS.firstOrNull { it.label.lowercase(Locale.US).replace(" ", "") == key }
            ?: EZ_GRINDERS.firstOrNull { option ->
                // Partial names ("Sculptor 078", "C40") match; one or two letters do not.
                val label = option.label.lowercase(Locale.US).replace(" ", "")
                key.length >= 3 && (label.contains(key) || key.contains(label))
            }
    }

    /**
     * How the grinder is set, in words: unit, filter range and step. Null for a grinder
     * the app does not know. Shown in the journal and sent to the AI so a grind change
     * comes back in the grinder's own unit and on its own marks.
     */
    fun scaleHint(name: String?): String? {
        val option = optionFor(name) ?: return null
        val compact = option.label.lowercase(Locale.US).replace(" ", "")
        val wheel = option.dashboardId?.let { id -> GetGrindersUseCase().invoke().find { it.id == id } }
        if (wheel != null && wheel.filterDialMin != null && wheel.filterDialMax != null) {
            val unit = if (wheel.dialStep < 1.0) "dial" else wheel.unitLabel
            val clicks = if (wheel.dialClickFactor != 1.0) {
                "; one dial number is ${trim(wheel.dialClickFactor)} ${wheel.unitLabel}"
            } else {
                ""
            }
            return "${option.label}: $unit ${wheel.formatDial(wheel.filterDialMin)}–${wheel.formatDial(wheel.filterDialMax)} " +
                "for pour-over, in steps of ${trim(wheel.dialStep)}$clicks"
        }
        val profile = profileFor(option, compact) ?: return null
        profile.clicksPerNumber?.let { n ->
            return "${option.label}: read as number.click (${profile.formatDial(profile.dialMin)}–${profile.formatDial(profile.dialMax)}, " +
                "$n clicks per number; 6.2 = number 6, click 2)"
        }
        val marks = if (profile.dialStep == 0.5) "half marks" else "steps of ${trim(profile.dialStep)}"
        return "${option.label}: ${profile.unitLabel} ${profile.formatDial(profile.dialMin)}–${profile.formatDial(profile.dialMax)}, in $marks"
    }

    /**
     * A small grind move in the grinder's own marks: "0.5–1 on the dial" for the
     * Sculptor 078, "0.2–0.3 on the dial" for a K-Ultra, "2–3 clicks" for a C40.
     * Unknown grinders fall back on what the setting looks like.
     */
    fun moveAmount(grinderName: String?, setting: String? = null): String {
        val option = optionFor(grinderName)
        if (option != null) {
            val compact = option.label.lowercase(Locale.US).replace(" ", "")
            val wheel = option.dashboardId?.let { id -> GetGrindersUseCase().invoke().find { it.id == id } }
            val profile = profileFor(option, compact)
            if (wheel == null && profile?.clicksPerNumber != null) return "2–3 clicks"
            val step = wheel?.dialStep ?: profile?.dialStep
            val unit = when {
                wheel != null -> if (wheel.dialStep < 1.0) "dial" else wheel.unitLabel
                else -> profile?.unitLabel ?: "clicks"
            }
            if (step != null) {
                return when {
                    step >= 1.0 -> "2–3 $unit"
                    step >= 0.5 -> "0.5–1 on the dial"
                    else -> "0.2–0.3 on the dial"
                }
            }
        }
        val decimal = setting?.trim()?.let { Regex("""^\d+[.,]\d""").containsMatchIn(it) } == true
        return if (decimal) "0.2–0.3 on the dial" else "2–3 steps or clicks"
    }

    /**
     * A journal setting ("12 dial" on the Sculptor 078, "8.2" on a K-Ultra, "43 clicks"
     * on a ZP6) back to Comandante clicks, so a brew from the journal can be the
     * starting recipe on any grinder. Null when the grinder or setting is unknown.
     */
    fun toC40(grinderName: String?, setting: String?): Double? {
        val option = optionFor(grinderName) ?: return null
        val compact = option.label.lowercase(Locale.US).replace(" ", "")
        val wheel = option.dashboardId?.let { id -> GetGrindersUseCase().invoke().find { it.id == id } }
        val profile = profileFor(option, compact)
        val number = Regex("""\d+(?:[.,]\d+)?""").find(setting.orEmpty())?.value ?: return null
        // A number.click dial (X64 SD "6.2") is read by its profile; everything else is a plain number.
        val value = profile?.parseDial(number) ?: number.replace(',', '.').toDoubleOrNull() ?: return null
        val microns = when {
            profile != null -> {
                // The wheel may count in a finer unit than the profile (ZP6: 43 clicks is dial 4.3).
                val factor = if (wheel != null) PROFILE_TO_WHEEL[profile.id] ?: 1.0 else 1.0
                profile.slope * (value / factor) + profile.intercept
            }
            wheel != null -> wheel.zeroOffsetMicrons + wheel.dialToClicks(value) * wheel.micronsPerUnit
            else -> return null
        }
        if (microns <= 0.0) return null
        return (microns / C40_PER_CLICK * 2).roundToInt() / 2.0
    }

    private fun profileFor(option: EzGrinderOption, compact: String): GrindConversionProfile? {
        val profileId = option.dashboardId?.let { PROFILE_FOR[it] }
            ?: when {
                compact.contains("sculptor") && compact.contains("078") -> "timemore_sculptor_078"
                compact.contains("x54") -> "mahlkonig_x54"
                compact.contains("x64") -> "mahlkonig_x64_sd"
                compact.contains("guerrero") -> "guerrero_gr64"
                else -> null
            }
        return profileId?.let { id -> GetGrindConversionProfilesUseCase().invoke().find { it.id == id } }
    }

    /** Category for the reference grind, from the brew screen's Comandante bands. */
    fun referenceSize(c40Clicks: Double, espresso: Boolean): GrindSize {
        if (espresso) return if (c40Clicks <= 12.0) GrindSize.EXTRA_FINE else GrindSize.FINE
        val c40 = GetGrindersUseCase().invoke().find { it.id == "comandante_c40_mk4" }
        return c40?.grindSizeForDial(c40Clicks)
            ?: GrindSize.entries.minBy { abs(it.microns - c40Clicks * C40_PER_CLICK) }
    }

    /** Middle of a category on the Comandante, for the on-device recipe. */
    fun referenceClicks(size: GrindSize, espresso: Boolean): Double {
        if (espresso) return if (size == GrindSize.EXTRA_FINE) 10.0 else 13.0
        val c40 = GetGrindersUseCase().invoke().find { it.id == "comandante_c40_mk4" }
        val band = c40?.dialBands?.firstOrNull { it.size == size }
        return band?.let { ((it.from + it.to) / 2).roundToInt().toDouble() }
            ?: (size.microns / C40_PER_CLICK).roundToInt().toDouble()
    }

    private fun onWheel(
        wheel: Grinder,
        value: Double,
        espresso: Boolean,
        reference: GrindSize,
        note: String?,
        extra: String
    ): EzGrind {
        val step = wheel.dialStep.coerceAtLeast(0.05)
        val rounded = (value / step).roundToInt() * step
        val label = wheel.formatDial(rounded)
        val unit = if (wheel.dialStep < 1.0) "dial" else wheel.unitLabel
        val clicks = if (wheel.dialClickFactor != 1.0) " (${wheel.dialToClicks(rounded)} ${wheel.unitLabel})" else ""
        val display = "$label $unit$clicks$extra"
        if (espresso) return EzGrind(display, null, reference, note)
        val onWheel = label in wheel.filterDialLabels()
        val size = if (onWheel) {
            wheel.grindSizeForDial(rounded) ?: wheel.nearestGrindSize(wheel.dialToClicks(rounded))
        } else {
            reference
        }
        val offWheel = if (onWheel) null else {
            "Outside the brew screen's pour-over wheel (${wheel.formatDial(wheel.filterDialMin ?: 0.0)}–" +
                "${wheel.formatDial(wheel.filterDialMax ?: 0.0)}), so the wheel keeps its own setting."
        }
        return EzGrind(display, label.takeIf { onWheel }, size, listOfNotNull(note, offWheel).joinToString(" ").ifBlank { null })
    }

    private fun trim(value: Double): String =
        if (abs(value - value.roundToInt()) < 1e-6) value.roundToInt().toString()
        else String.format(Locale.US, "%.1f", value)
}
