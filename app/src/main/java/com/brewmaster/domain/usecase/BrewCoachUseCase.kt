package com.brewmaster.domain.usecase

import com.brewmaster.domain.model.BrewSymptom
import com.brewmaster.domain.roast.GrindBridge
import javax.inject.Inject

data class BrewCoachAdvice(
    val diagnosis: String,
    val primaryFix: String,
    val secondaryFixes: List<String>,
    val timeNote: String?,
    val suggestedSymptom: BrewSymptom?
)

/**
 * Post-brew coach: brew time + taste → one primary lever (grind first).
 */
class BrewCoachUseCase @Inject constructor() {

    operator fun invoke(
        elapsedSec: Int,
        targetSec: Int,
        symptom: BrewSymptom?,
        /** The grinder used, so "1–2 clicks" becomes that grinder's own step ("0.5–1 on the dial"). */
        grinderName: String? = null,
        grinderSetting: String? = null
    ): BrewCoachAdvice {
        val move = GrindBridge.moveAmount(grinderName, grinderSetting)
        fun local(fix: String) = fix.replace("(1–2 clicks)", "($move)")
        val timeNote = when {
            elapsedSec < 120 -> "Brew finished fast (<2:00) — usually too coarse or channeling."
            elapsedSec > 240 -> "Brew ran long (>4:00) — usually too fine or clogged."
            elapsedSec < targetSec - 30 -> "A bit faster than target ${format(targetSec)}."
            elapsedSec > targetSec + 30 -> "A bit slower than target ${format(targetSec)}."
            else -> null
        }

        val fromTime: BrewSymptom? = when {
            elapsedSec < 120 -> BrewSymptom.FAST
            elapsedSec > 240 -> BrewSymptom.SLOW
            else -> null
        }

        val chosen = symptom ?: fromTime
        if (chosen == null) {
            return BrewCoachAdvice(
                diagnosis = "No taste selected.",
                primaryFix = "Pick how it tasted before changing grind or temperature.",
                secondaryFixes = emptyList(),
                timeNote = timeNote,
                suggestedSymptom = null
            )
        }
        val primary = chosen.fixes.firstOrNull()?.let(::local)
            ?: "Change one variable next cup — usually grind by $move."

        return BrewCoachAdvice(
            diagnosis = chosen.diagnosis,
            primaryFix = primary,
            secondaryFixes = chosen.fixes.drop(1).take(2).map(::local),
            timeNote = timeNote,
            suggestedSymptom = fromTime
        )
    }

    private fun format(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)
}
