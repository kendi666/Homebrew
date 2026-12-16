package com.brewmaster.domain.coach

import com.brewmaster.domain.model.BrewLog
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dialing in one bean over several brews: what changed from the brew before, what
 * the cup did, and which brew is the reference. The calibration-card rule is to
 * change one thing at a time, so more than one change is pointed out.
 */
object Calibration {

    private fun key(log: BrewLog): String? =
        log.beanName.trim().lowercase(Locale.ROOT).takeIf { it.isNotBlank() && it != "untitled" }

    /** Each brew's previous brew of the same beans. "Untitled" brews are not linked. */
    fun previousOf(logs: List<BrewLog>): Map<Int, BrewLog> {
        val last = mutableMapOf<String, BrewLog>()
        val out = mutableMapOf<Int, BrewLog>()
        logs.sortedBy { it.createdAt }.forEach { log ->
            val bean = key(log) ?: return@forEach
            last[bean]?.let { out[log.id] = it }
            last[bean] = log
        }
        return out
    }

    /** The latest brew per bean that tasted balanced: its reference recipe. */
    fun referenceIds(logs: List<BrewLog>): Set<Int> =
        logs.filter { key(it) != null && BrewResult.isBalanced(it) }
            .groupBy { key(it) }
            .mapNotNull { (_, brews) -> brews.maxByOrNull { it.createdAt }?.id }
            .toSet()

    /** Beans brewed at least twice, newest name spelling, for the journal filter. */
    fun beansBeingDialedIn(logs: List<BrewLog>): List<String> =
        logs.filter { key(it) != null }
            .groupBy { key(it) }
            .filter { it.value.size >= 2 }
            .map { (_, brews) -> brews.maxBy { it.createdAt }.beanName.trim() }
            .sortedBy { it.lowercase(Locale.ROOT) }

    fun sameBean(log: BrewLog, name: String): Boolean =
        log.beanName.trim().equals(name.trim(), ignoreCase = true)

    /** What was changed from [previous] to [log], in a few words each. */
    fun changes(previous: BrewLog, log: BrewLog, techniqueNames: Map<String, String>): List<String> {
        val out = mutableListOf<String>()
        if (previous.techniqueId != log.techniqueId) {
            out += "method ${techniqueNames[previous.techniqueId] ?: previous.techniqueId} → ${techniqueNames[log.techniqueId] ?: log.techniqueId}"
        }
        if (previous.dripper.orEmpty() != log.dripper.orEmpty()) {
            out += "dripper ${previous.dripper ?: "–"} → ${log.dripper ?: "–"}"
        }
        val sameGrinder = previous.grinderName.orEmpty().equals(log.grinderName.orEmpty(), ignoreCase = true)
        when {
            !sameGrinder && previous.grinderName != null && log.grinderName != null ->
                out += "grinder ${previous.grinderName} → ${log.grinderName}"
            previous.grinderSetting.orEmpty() != log.grinderSetting.orEmpty() ->
                out += "grind ${previous.grinderSetting ?: "–"} → ${log.grinderSetting ?: "–"}"
            previous.grinderSetting == null && log.grinderSetting == null && previous.grindSize != log.grindSize ->
                out += "grind ${previous.grindSize.label} → ${log.grindSize.label}"
        }
        if (previous.tempUsed != null && log.tempUsed != null && previous.tempUsed != log.tempUsed) {
            out += "${previous.tempUsed} → ${log.tempUsed} °C"
        }
        if (abs(previous.ratio - log.ratio) >= 0.05) out += "1:${one(previous.ratio)} → 1:${one(log.ratio)}"
        if (abs(previous.coffeeWeight - log.coffeeWeight) >= 0.05) {
            out += "dose ${one(previous.coffeeWeight)} → ${one(log.coffeeWeight)} g"
        }
        if (previous.isIce != log.isIce) out += if (log.isIce) "hot → iced" else "iced → hot"
        if (previous.water != null && log.water != null && !previous.water.equals(log.water, ignoreCase = true)) {
            out += "water ${previous.water} → ${log.water}"
        }
        return out
    }

    /** How the cup moved from [previous] to [log]: rating, extraction, time. Null when nothing comparable. */
    fun result(previous: BrewLog, log: BrewLog): String? {
        val parts = mutableListOf<String>()
        if (previous.rating != log.rating) parts += "★${previous.rating} → ★${log.rating}"
        val before = previous.extractionPercent
        val after = log.extractionPercent
        if (before != null && after != null) parts += "EXT ${one(before)} → ${one(after)} %"
        val t0 = previous.brewTimeSec
        val t1 = log.brewTimeSec
        if (t0 != null && t1 != null && abs(t0 - t1) >= 10) parts += "time ${clock(t0)} → ${clock(t1)}"
        return parts.joinToString(" · ").ifBlank { null }
    }

    private fun clock(sec: Int): String = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)

    private fun one(value: Double): String =
        if (abs(value - value.roundToInt()) < 0.05) value.roundToInt().toString()
        else String.format(Locale.US, "%.1f", value)
}
