package com.brewmaster.domain.model

import kotlin.math.round

/**
 * Linear dial ↔ micron map used by the Grind Converter.
 *
 * micron ≈ slope * dial + intercept
 *
 * FM 120 is the master scale. Always dial to taste.
 */
data class GrindConversionProfile(
    val id: String,
    val name: String,
    val brand: String,
    /** Microns gained per dial unit. */
    val slope: Double,
    /** Micron estimate at dial 0. */
    val intercept: Double,
    val dialMin: Double,
    val dialMax: Double,
    val dialStep: Double,
    val unitLabel: String = "dial",
    val note: String? = null,
    /** True when slope/intercept come from a published/shared chart. */
    val calibrated: Boolean = false,
    /**
     * Set for dials read as "number.click" (Mahlkönig X64 SD: 6.2 = number 6, click 2).
     * The dial value is then the total click count from zero, and slope is per click.
     */
    val clicksPerNumber: Int? = null
) {
    fun dialToMicron(dial: Double): Double = slope * dial + intercept

    fun micronToDial(micron: Double): Double {
        if (slope == 0.0) return dialMin
        val raw = (micron - intercept) / slope
        return roundToStep(raw.coerceIn(dialMin, dialMax), dialStep)
    }

    fun formatDial(dial: Double): String {
        clicksPerNumber?.let { n ->
            val total = kotlin.math.round(dial).toInt().coerceAtLeast(0)
            return "${total / n}.${total % n}"
        }
        return if (dialStep >= 1.0) {
            dial.toInt().toString()
        } else if (dialStep >= 0.5) {
            String.format(java.util.Locale.US, "%.1f", dial)
        } else {
            String.format(java.util.Locale.US, "%.1f", dial)
        }
    }

    /** Reads a typed or saved setting: "6.2" on a number.click dial is 6 × clicks + 2; else a plain number. */
    fun parseDial(text: String): Double? {
        val clean = text.trim().replace(',', '.')
        val n = clicksPerNumber ?: return clean.toDoubleOrNull()
        val m = Regex("""^(\d+)(?:\.(\d))?$""").find(clean) ?: return null
        val number = m.groupValues[1].toInt()
        val click = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (click >= n) return null
        return (number * n + click).toDouble()
    }

    fun dialOptions(): List<Double> {
        val out = mutableListOf<Double>()
        var v = dialMin
        val step = dialStep.coerceAtLeast(0.05)
        while (v <= dialMax + step * 0.01) {
            out += roundToStep(v, step)
            v += step
        }
        return out.distinct()
    }

    companion object {
        fun roundToStep(value: Double, step: Double): Double {
            if (step <= 0.0) return value
            return round(value / step) * step
        }
    }
}

data class GrindConversionResult(
    val source: GrindConversionProfile,
    val sourceDial: Double,
    val estimatedMicron: Double,
    val targets: List<ConvertedGrindDial>,
    /** The typed dial was outside the source grinder and was moved to its limit. */
    val sourceClamped: Boolean = false
)

data class ConvertedGrindDial(
    val profile: GrindConversionProfile,
    val dial: Double,
    val micronCheck: Double,
    /** The bridge value is finer than this grinder's lowest dial; [dial] is its limit. */
    val belowRange: Boolean = false,
    /** The bridge value is coarser than this grinder's highest dial; [dial] is its limit. */
    val aboveRange: Boolean = false
) {
    val outOfRange: Boolean get() = belowRange || aboveRange
}
