package com.brewmaster.domain.coach

import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.roast.GrindBridge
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

    /** What a refractometer reading makes mandatory for the next brew. */
    enum class Need(val instruction: String) {
        LESS_EXTRACTION("lower the extraction: grind coarser or water cooler"),
        MORE_EXTRACTION("raise the extraction: grind finer or water hotter"),
        LONGER_RATIO("lower the strength: a longer ratio (more water per gram of coffee)"),
        SHORTER_RATIO("raise the strength: a shorter ratio (less water per gram of coffee)")
    }

    /**
     * The correction the measurement requires, or null when there is no reading or
     * it is inside the target box. Extraction comes first (grind and temperature),
     * strength second (ratio), the way the calibration card orders them.
     */
    fun measuredNeed(log: BrewLog): Need? {
        val ext = log.extractionPercent ?: return null
        val tds = log.tds ?: return null
        return when {
            ext > EXT_MAX -> Need.LESS_EXTRACTION
            ext < EXT_MIN -> Need.MORE_EXTRACTION
            tds > TDS_MAX -> Need.LONGER_RATIO
            tds < TDS_MIN -> Need.SHORTER_RATIO
            else -> null
        }
    }

    /** "Based on: TDS 1.39 % · EXT 22.3 % (measured), taste" — shown under the advice. */
    fun basis(log: BrewLog): String {
        val ext = log.extractionPercent
        val tds = log.tds
        val taste = readTaste(log.notes).any
        return when {
            ext != null && tds != null -> {
                val role = if (measuredNeed(log) != null) "measured, leads" else "measured, inside target; taste decides"
                "Based on: TDS ${pct(tds, 2)} · EXT ${pct(ext)} ($role)" + if (taste) " + taste" else ""
            }
            else -> "Based on: taste (no TDS reading)"
        }
    }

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

    /** What the taste note says, in English or Indonesian (the after-brew choices included). */
    data class TasteRead(
        val balanced: Boolean,
        val bitter: Boolean,
        val sour: Boolean,
        val weak: Boolean,
        val strong: Boolean,
        val flat: Boolean,
        val slow: Boolean
    ) {
        /** Bitter and sour at once: uneven extraction, not a recipe number. */
        val uneven: Boolean get() = bitter && sour
        val any: Boolean get() = balanced || bitter || sour || weak || strong || flat || slow
    }

    fun readTaste(notes: String?): TasteRead {
        val taste = notes.orEmpty().lowercase(Locale.ROOT)
        fun has(vararg words: String) = words.any { it in taste }
        return TasteRead(
            balanced = has("balanced", "just right", "seimbang", "pas banget", "sudah pas", "enak banget"),
            bitter = has("bitter", "pahit", "astring", "sepat", "drying", "dry finish", "kering", "harsh", "over-extract"),
            sour = has("sour", "asam", "kecut", "salty", "asin", "thin", "under-extract", "drains too fast"),
            weak = has("weak", "watery", "encer", "hambar", "tipis"),
            strong = has("too strong", "heavy", "pekat", "kental", "terlalu kuat"),
            flat = has("flat", "muted", "datar"),
            slow = has("too slow", "clog", "lambat", "mampet")
        )
    }

    /** The after-brew "Balanced / just right" choice, or a note that says the same. */
    fun isBalanced(log: BrewLog): Boolean = readTaste(log.notes).let { it.balanced && !it.bitter && !it.sour }

    /**
     * One change for the next brew, worked out on the phone. Used when there is no
     * API key or the OpenAI call fails. With a TDS reading the numbers lead and the
     * taste breaks ties; without one, the taste alone decides, the way a calibration
     * card reads the cup: under-extracted (sour, thin) → finer; over-extracted
     * (bitter, dry) → coarser; weak or strong → ratio; balanced → keep.
     */
    fun localAdvice(log: BrewLog): String? {
        val read = readTaste(log.notes)
        val ext = log.extractionPercent
        val tds = log.tds
        if (ext == null || tds == null) return tasteAdvice(log, read)
        val bitter = read.bitter
        val sour = read.sour
        val grind = log.grinderSetting?.takeIf { it.isNotBlank() }
            ?.let { "${log.grinderName?.let { name -> "$name " }.orEmpty()}$it" }
            ?: "the grinder"
        // "8.2" on a K-Ultra moves by tenths, the Sculptor 078 by half marks; "24" clicks or Encore steps by whole numbers.
        val amount = GrindBridge.moveAmount(log.grinderName, log.grinderSetting)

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

    /** No refractometer: one change from the taste alone. Null when the note says nothing usable. */
    private fun tasteAdvice(log: BrewLog, read: TasteRead): String? {
        val grind = log.grinderSetting?.takeIf { it.isNotBlank() }
            ?.let { "${log.grinderName?.let { name -> "$name " }.orEmpty()}$it" }
            ?: "the grinder"
        val amount = GrindBridge.moveAmount(log.grinderName, log.grinderSetting)
        fun ratio(up: Boolean): String {
            val next = if (up) log.ratio + 1.0 else (log.ratio - 1.0).coerceAtLeast(10.0)
            return "Ratio: 1:${one(log.ratio)} → 1:${one(next)} (${(log.coffeeWeight * next).roundToInt()} g water)"
        }
        val lines = when {
            read.balanced && !read.bitter && !read.sour -> listOf(
                "None: keep this recipe",
                "Why: the cup tasted balanced, so this is the reference for these beans.",
                "Expect: the same cup. To explore, change one thing only."
            )
            read.uneven -> listOf(
                "Pour: even out the bloom and the pours",
                "Why: bitter and sour together means some grounds over- and some under-extracted; the numbers are not the problem.",
                "Expect: a cleaner cup at the same recipe. Swirl after the bloom and keep the water level even."
            )
            read.bitter || read.slow -> listOf(
                "Grind: $grind → $amount coarser",
                "Why: a bitter, dry or slow cup is over-extracted; a coarser grind pulls less.",
                "Expect: a shorter brew, less bitterness. If it is already coarse, try 1–2 °C cooler next."
            )
            read.sour -> listOf(
                "Grind: $grind → $amount finer",
                "Why: a sour, sharp or thin cup is under-extracted; a finer grind pulls more.",
                "Expect: a longer brew, more sweetness. If it is already fine, try 1–2 °C hotter next."
            )
            read.weak -> listOf(
                ratio(up = false),
                "Why: a weak or watery cup needs more coffee per water; ratio sets the strength.",
                "Expect: a stronger cup with the same balance."
            )
            read.strong -> listOf(
                ratio(up = true),
                "Why: a heavy or too strong cup needs more water; ratio sets the strength.",
                "Expect: a lighter cup with the same balance."
            )
            read.flat -> listOf(
                "Temperature: ${log.tempUsed?.let { "$it °C → ${(it + 2).coerceAtMost(100)} °C" } ?: "+2 °C"}",
                "Why: a flat, muted cup often needs hotter water to lift the aromatics.",
                "Expect: more aroma and sweetness. Check the roast date too."
            )
            else -> return null
        }
        return lines.joinToString("\n")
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
