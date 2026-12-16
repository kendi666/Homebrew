package com.brewmaster.domain.coach

import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.gear.Waters
import com.brewmaster.domain.roast.GrindBridge
import java.util.Locale
import kotlin.math.roundToInt

data class FeedbackOutcome(
    /** Text for the journal card: "Change: from → to", then Why and Expect lines. */
    val advice: String?,
    /** Why OpenAI gave no advice. Null when [advice] came from OpenAI. */
    val error: String?
)

/**
 * Asks OpenAI for exactly one change to the next brew of the same beans, from the
 * refractometer result, the brew details and the taste note. Earlier entries for the
 * same beans go along so it can see what was already tried.
 */
object BrewFeedbackClient {
    private val CHANGES = setOf("grind", "ratio", "temperature", "pour", "none")

    fun nextBrew(
        apiKey: String,
        log: BrewLog,
        techniqueName: String,
        history: List<BrewLog>,
        techniqueNames: Map<String, String>
    ): FeedbackOutcome {
        val ext = log.extractionPercent
        if (ext == null && !BrewResult.readTaste(log.notes).any && log.notes.isNullOrBlank()) {
            return FeedbackOutcome(null, "Add how the cup tasted (or a TDS reading) first.")
        }
        val need = BrewResult.measuredNeed(log)
        val measureLines = if (ext != null) {
            "Targets: extraction ${BrewResult.EXT_MIN.roundToInt()}–${BrewResult.EXT_MAX.roundToInt()} %, " +
                "strength (TDS) ${BrewResult.TDS_MIN}–${BrewResult.TDS_MAX} %. " +
                "Extraction is computed as TDS × cup weight ÷ dose; do not recompute it. " +
                "The measured numbers decide the correction; the taste note only chooses between options " +
                "that go the same way, or decides when the numbers are inside the target box. " +
                (need?.let { "REQUIRED by the measurement: ${it.instruction}. Your one change must do this." }
                    ?: "The measurement is inside the target box: let the taste note choose the change, or none.")
        } else {
            "There is no refractometer reading. Judge from the taste note, the rating and the brew time only."
        }

        val earlier = history
            .filter { it.id != log.id && it.createdAt < log.createdAt }
            .sortedByDescending { it.createdAt }
            .take(3)
        val historyText = if (earlier.isEmpty()) {
            "None."
        } else {
            earlier.joinToString("\n") { "- " + describe(it, techniqueNames[it.techniqueId] ?: it.techniqueId, withAdvice = true) }
        }

        val prompt = """
            You are a filter-coffee brewing coach. Suggest exactly ONE change for the next brew of the same beans.
            $measureLines
            Reading the cup: under-extracted (sour, sharp, thin, hollow) → finer grind, or hotter water, or a shorter ratio.
            Over-extracted (bitter, astringent, dry, harsh) → coarser grind, or cooler water, or a longer ratio.
            Weak or watery → shorter ratio. Too strong or heavy → longer ratio.
            Bitter and sour together → uneven extraction: change "pour", not the recipe numbers.
            Balanced or just right → change "none": it is the reference recipe for these beans.
            ${if (log.notes.orEmpty().contains("Notes tasted:")) """
            The note lists which of the roaster's tasting notes came through and which were missed. Aim the one change at the missed notes:
            missing bright, fruit or floral notes with a dry, bitter or dull finish → over-extraction (coarser or cooler);
            missing sweetness, body or the darker notes (chocolate, tea, caramel) with a sharp or thin cup → under-extraction (finer or hotter);
            notes present but faint → strength (shorter ratio).
            """.trimIndent() else ""}
            Rules: grind and temperature move extraction; ratio moves intensity. Change one thing only.
            A grind change is on the same grinder, in its own unit (steps, clicks, or dial), by a small amount.
            Change temperature only by 1–2 °C.
            Do not repeat a change that an earlier brew already tried unless the result says it went the wrong way.

            This brew:
            ${describe(log, techniqueName, withAdvice = false)}
            ${ext?.let { "Extraction: ${one(it)} %." } ?: "Extraction: not measured."}
            ${GrindBridge.scaleHint(log.grinderName)?.let { "Grinder scale: $it. A grind \"to\" value must be on these marks." }.orEmpty()}

            Earlier brews of these beans, newest first:
            $historyText

            Write "why" and "expect" in the same language as the taste note (English if there is none), one short sentence each.
            change is one of: grind, ratio, temperature, pour, none.
            from and to are short values with units, e.g. "24 clicks" → "26 clicks", "7.0 dial" → "7.5 dial", "1:15" → "1:16", "93 °C" → "91 °C".
            Reply with a JSON object only:
            {"change":"","from":"","to":"","why":"","expect":""}
        """.trimIndent()

        val raw = OpenAiChat.request(apiKey, prompt, maxTokens = 350)
        val json = raw.json ?: return FeedbackOutcome(null, raw.error ?: "The OpenAI call failed.")
        val change = json.optString("change").trim().lowercase(Locale.ROOT)
        if (change !in CHANGES) return FeedbackOutcome(null, "OpenAI replied without a single change.")
        val from = json.optString("from").trim()
        val to = json.optString("to").trim()
        val why = json.optString("why").trim()
        val expect = json.optString("expect").trim()
        if (change != "none" && to.isBlank()) {
            return FeedbackOutcome(null, "OpenAI named a change but no new value.")
        }
        // A reading is binding: an answer that goes the other way is not shown.
        if (need != null && !obeys(need, change, from, to)) {
            return FeedbackOutcome(
                null,
                "OpenAI's change ($change ${from.ifBlank { "?" }} → ${to.ifBlank { "?" }}) went against the measurement, " +
                    "which needs to ${need.instruction.substringBefore(":")}; the measured rule was used."
            )
        }

        val head = if (change == "none") {
            "None: keep this recipe"
        } else {
            val label = change.replaceFirstChar { it.titlecase(Locale.ROOT) }
            if (from.isBlank()) "$label: → $to" else "$label: $from → $to"
        }
        val text = buildList {
            add(head)
            if (why.isNotBlank()) add("Why: $why")
            if (expect.isNotBlank()) add("Expect: $expect")
        }.joinToString("\n")
        return FeedbackOutcome(text, null)
    }

    /**
     * Does the change go the way the measurement requires? Grind numbers grow
     * coarser on every grinder in the app (clicks, steps and dials alike).
     */
    private fun obeys(need: BrewResult.Need, change: String, from: String, to: String): Boolean {
        val ratio = change == "ratio"
        val a = firstNumber(from, last = ratio) ?: return false
        val b = firstNumber(to, last = ratio) ?: return false
        return when (need) {
            BrewResult.Need.LESS_EXTRACTION -> (change == "grind" && b > a) || (change == "temperature" && b < a)
            BrewResult.Need.MORE_EXTRACTION -> (change == "grind" && b < a) || (change == "temperature" && b > a)
            BrewResult.Need.LONGER_RATIO -> ratio && b > a
            BrewResult.Need.SHORTER_RATIO -> ratio && b < a
        }
    }

    /** First number in "7.0 dial" or "93 °C"; the last one in "1:16" (the water side). */
    private fun firstNumber(text: String, last: Boolean): Double? {
        val numbers = Regex("""\d+(?:[.,]\d+)?""").findAll(text).map { it.value.replace(',', '.') }.toList()
        val pick = if (last) numbers.lastOrNull() else numbers.firstOrNull()
        return pick?.toDoubleOrNull()
    }

    /** One line about a journal entry, for any prompt. */
    fun describeBrew(log: BrewLog, techniqueName: String): String = describe(log, techniqueName, withAdvice = true)

    private fun describe(log: BrewLog, techniqueName: String, withAdvice: Boolean): String {
        val parts = mutableListOf<String>()
        parts += "beans ${log.beanName}"
        parts += "method $techniqueName"
        parts += "dose ${one(log.coffeeWeight)} g, water ${log.waterWeight.roundToInt()} g (1:${one(log.ratio)})"
        if (log.isIce) parts += "iced"
        log.dripper?.let { name -> parts += "dripper ${Drippers.byName(name)?.describe() ?: name}" }
        log.water?.let { name -> parts += "water ${Waters.byName(name)?.describe() ?: name}" }
        log.tempUsed?.let { parts += "kettle $it °C" }
        log.grinderSetting?.takeIf { it.isNotBlank() }?.let { setting ->
            parts += "grinder ${log.grinderName ?: "unknown"} at $setting"
        }
        if (log.grinderSetting.isNullOrBlank()) parts += "grind category ${log.grindSize.label}"
        log.brewTimeSec?.let { parts += String.format(Locale.US, "brew time %d:%02d", it / 60, it % 60) }
        log.tds?.let { parts += "TDS ${String.format(Locale.US, "%.2f", it)} %" }
        log.beverageWeight?.let { parts += "cup ${one(it)} g" }
        log.extractionPercent?.let { parts += "extraction ${one(it)} %" }
        parts += "rating ${log.rating}/5"
        log.notes?.takeIf { it.isNotBlank() }?.let { parts += "taste: \"${it.take(200)}\"" }
        log.nextBrewAdvice?.takeIf { withAdvice && it.isNotBlank() }?.let { advice ->
            parts += "advice given after it: ${advice.lineSequence().firstOrNull().orEmpty()}"
        }
        return parts.joinToString("; ")
    }

    private fun one(value: Double): String = String.format(Locale.US, "%.1f", value)
}
