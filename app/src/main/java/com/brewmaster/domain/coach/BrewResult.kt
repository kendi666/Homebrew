package com.brewmaster.domain.coach

import com.brewmaster.domain.model.BrewLog
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Reading a refractometer result against filter-coffee targets.
 * Extraction 18–22 % is the SCA brewing-control-chart window. Strength 1.15–1.45 %
 * widens the SCA 1.15–1.35 % box a little for modern pour-over.
 */
object BrewResult {
    const val EXT_MIN = 18.0
    const val EXT_MAX = 22.0
    const val TDS_MIN = 1.15
    const val TDS_MAX = 1.45

    /** Water a pour-over bed keeps, in g per g of coffee. Used only for the cup estimate. */
    private const val RETENTION = 2.0

    /** Rough cup weight when it was not weighed: water poured minus what the bed keeps. */
    fun estimatedBeverage(log: BrewLog): Double =
        (log.waterWeight - log.coffeeWeight * RETENTION).coerceAtLeast(0.0)

    /** "Strong · ideal extraction" style label, or null without a result. */
    fun verdict(log: BrewLog): String? {
        val ext = log.extractionPercent ?: return null
        val tds = log.tds ?: return null
        val strength = when {
            tds > TDS_MAX -> "Strong"
            tds < TDS_MIN -> "Weak"
            else -> "Balanced strength"
        }
        val extraction = when {
            ext > EXT_MAX -> "over-extracted"
            ext < EXT_MIN -> "under-extracted"
            else -> "ideal extraction"
        }
        return "$strength · $extraction"
    }

    /**
     * One change for the next brew, worked out on the phone. Used when there is no
     * API key or the OpenAI call fails. Taste words (English or Indonesian) break ties.
     */
    fun localAdvice(log: BrewLog): String? {
        val ext = log.extractionPercent ?: return null
        val tds = log.tds ?: return null
        val taste = log.notes.orEmpty().lowercase(Locale.ROOT)
        val bitter = listOf("bitter", "pahit", "astring", "sepat", "dry", "kering", "harsh").any { it in taste }
        val sour = listOf("sour", "asam", "kecut", "salty", "asin", "thin").any { it in taste }
        val grind = log.grinderSetting?.takeIf { it.isNotBlank() }
            ?.let { "${log.grinderName?.let { name -> "$name " }.orEmpty()}$it" }
            ?: "the grinder"
        // "8.2" on a K-Ultra moves by tenths, the Sculptor 078 by half marks; "24" clicks or Encore steps by whole numbers.
        val dialSetting = log.grinderSetting?.trim()?.let { Regex("""^\d+[.,]\d""").containsMatchIn(it) } == true
        val halfMarks = log.grinderName.orEmpty().contains("sculptor", ignoreCase = true)
        val amount = when {
            halfMarks -> "0.5–1 on the dial"
            dialSetting -> "0.2–0.3 on the dial"
            else -> "2–3 steps/clicks"
        }

        return when {
            ext > EXT_MAX || (bitter && ext >= 20.0) -> listOf(
                "Grind: $grind → $amount coarser",
                "Why: extraction ${pct(ext)}${if (bitter) " and a bitter finish" else ""} — a coarser grind drains faster and pulls less of the late, bitter compounds.",
                "Expect: a shorter brew and extraction about 1 % lower."
            ).joinToString("\n")

            ext < EXT_MIN || (sour && ext <= 20.0) -> listOf(
                "Grind: $grind → $amount finer",
                "Why: extraction ${pct(ext)}${if (sour) " and a sour or thin taste" else ""} — the cup needs more pulled from the coffee.",
                "Expect: a longer brew and extraction about 1 % higher."
            ).joinToString("\n")

            tds > TDS_MAX -> ratioAdvice(log, ext, tds, up = true)
            tds < TDS_MIN -> ratioAdvice(log, ext, tds, up = false)

            else -> listOf(
                "None: keep this recipe",
                "Why: strength ${pct(tds, 2)} and extraction ${pct(ext)} are both inside the target box.",
                "Expect: the same cup. Change one thing only if the taste asks for it."
            ).joinToString("\n")
        }
    }

    /** Extraction stays about the same; more or less water moves strength. */
    private fun ratioAdvice(log: BrewLog, ext: Double, tds: Double, up: Boolean): String {
        val now = log.ratio
        val next = if (up) now + 1.0 else (now - 1.0).coerceAtLeast(10.0)
        val water = log.coffeeWeight * next
        val retained = (log.waterWeight - (log.beverageWeight ?: estimatedBeverage(log))).coerceAtLeast(0.0)
        val cup = (water - retained).coerceAtLeast(1.0)
        val expected = ext * log.coffeeWeight / cup
        return listOf(
            "Ratio: 1:${one(now)} → 1:${one(next)} (${water.roundToInt()} g water)",
            "Why: strength ${pct(tds, 2)} is ${if (up) "above" else "below"} ${pct(if (up) TDS_MAX else TDS_MIN, 2)} while extraction ${pct(ext)} is fine.",
            "Expect: TDS about ${pct(expected, 2)} at the same extraction."
        ).joinToString("\n")
    }

    fun pct(value: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f %%", value)

    fun one(value: Double): String = String.format(Locale.US, "%.1f", value)
}
