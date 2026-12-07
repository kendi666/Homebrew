package com.brewmaster.domain.roast

import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.RoastClass
import com.brewmaster.domain.model.planFor
import com.brewmaster.domain.usecase.GetGrindConversionProfilesUseCase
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

data class EzOutcome(
    val advice: EzBrewAdvice?,
    /** Why the Cursor call did not produce advice. Null when [advice] came from Cursor. */
    val error: String?
)

data class EzBrewAdvice(
    val roast: RoastClass,
    val readsLight: Boolean,
    val grindSetting: String,
    val methodId: String,
    val methodName: String,
    val tempMin: Int,
    val tempMax: Int,
    /** True when the on-device map was used instead of the AI. */
    val fromDevice: Boolean
)

/**
 * Cursor user API keys can start coding agents. They cannot request a vision
 * completion. Do not log the key. Do not call Cloud Agents for a bean photo.
 */
object EzBrewClient {
    const val NO_VISION = "A Cursor API key cannot request a photo completion. Cursor's API runs coding agents, not a vision model that returns text."

    fun readRoast(apiKey: String, @Suppress("UNUSED_PARAMETER") jpeg: ByteArray): EzOutcome {
        if (apiKey.isBlank()) return EzOutcome(null, "API key is empty.")
        return EzOutcome(null, NO_VISION)
    }

    fun advise(
        apiKey: String,
        @Suppress("UNUSED_PARAMETER") jpeg: ByteArray,
        @Suppress("UNUSED_PARAMETER") manual: Boolean,
        @Suppress("UNUSED_PARAMETER") grinder: String
    ): EzOutcome {
        if (apiKey.isBlank()) return EzOutcome(null, "API key is empty.")
        return EzOutcome(null, NO_VISION)
    }

    fun fallback(roast: RoastClass, manual: Boolean, grinder: String): EzBrewAdvice {
        val plan = planFor(roast)
        val grind = if (manual) plan.manualGrind else plan.espressoGrind
        return EzBrewAdvice(
            roast = roast,
            readsLight = roast == RoastClass.FILTER,
            grindSetting = fallbackDial(grinder, grind),
            methodId = plan.techniqueId,
            methodName = plan.techniqueName,
            tempMin = plan.tempMin,
            tempMax = plan.tempMax,
            fromDevice = true
        )
    }

    private fun fallbackDial(grinder: String, grind: GrindSize): String {
        val compact = grinder.lowercase().replace(" ", "")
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
        val brandKey = brand.lowercase().replace(" ", "")
        if (brandKey.length > 2 && brandKey in compact) score += 2
        name.lowercase().split(' ', '/', '-').forEach { part ->
            val key = part.replace(" ", "")
            if (key.length >= 3 && key in compact) score += 3
        }
        return score
    }
}
