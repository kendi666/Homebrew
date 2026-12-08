package com.brewmaster.domain.coach

import com.brewmaster.domain.ai.OpenAiChat
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.gear.Drippers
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
            ?: return FeedbackOutcome(null, "Add the TDS and the cup weight first.")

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
            Targets: extraction ${BrewResult.EXT_MIN.roundToInt()}–${BrewResult.EXT_MAX.roundToInt()} %, strength (TDS) ${BrewResult.TDS_MIN}–${BrewResult.TDS_MAX} %.
            When the taste note and the numbers disagree, the taste note wins.
            Rules: a grind change is on the same grinder, in its own unit (steps, clicks, or dial), by a small amount.
            Use grind for extraction and for bitter or sour finishes; use ratio for strength; change temperature only by 1–2 °C.
            Do not repeat a change that an earlier brew already tried unless the numbers say it went the wrong way.
            Extraction is computed as TDS × cup weight ÷ dose; do not recompute it.

            This brew:
            ${describe(log, techniqueName, withAdvice = false)}
            Extraction: ${one(ext)} %.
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

    private fun describe(log: BrewLog, techniqueName: String, withAdvice: Boolean): String {
        val parts = mutableListOf<String>()
        parts += "beans ${log.beanName}"
        parts += "method $techniqueName"
        parts += "dose ${one(log.coffeeWeight)} g, water ${log.waterWeight.roundToInt()} g (1:${one(log.ratio)})"
        if (log.isIce) parts += "iced"
        log.dripper?.let { name -> parts += "dripper ${Drippers.byName(name)?.describe() ?: name}" }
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
