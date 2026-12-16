package com.brewmaster.domain.roast

import com.brewmaster.domain.model.CoffeeBean
import com.brewmaster.domain.model.CoffeeProcess
import com.brewmaster.domain.model.TargetProfile
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * What the roaster says about the beans: read from the bag label, taken from a
 * saved bean, or typed. Every field is optional and editable.
 */
data class BeanInfo(
    val roaster: String = "",
    val name: String = "",
    val origin: String = "",
    val process: String = "",
    val variety: String = "",
    /** As printed: "light", "filter", "omni", … Empty when the bag does not say. */
    val roastLevel: String = "",
    val tastingNotes: String = "",
    /** yyyy-MM-dd when known. */
    val roastDate: String = "",
    /** The roaster's water temperature as printed ("92", "90-93"). A hint for the AI, not a rule. */
    val brewTemp: String = "",
    /** The roaster's ratio as water per gram of coffee ("16" for 1:16). A hint for the AI, not a rule. */
    val brewRatio: String = "",
    /** The app's process preset the label reading picked ("Anaerobic Natural"), if any. */
    val presetName: String = "",
    /** Set when this came from a saved bean; that bean is reused instead of saved again. */
    val savedId: Int? = null
) {
    val isEmpty: Boolean
        get() = listOf(roaster, name, origin, process, variety, roastLevel, tastingNotes, roastDate, brewTemp, brewRatio)
            .all { it.isBlank() }

    /** "tadasih September Filterblend" — what the journal and the bean list show. */
    val displayName: String
        get() = listOf(roaster, name).filter { it.isNotBlank() }.joinToString(" ").trim()

    /** The roaster's temperature as one number (the middle of a range), or null. */
    fun suggestedTemp(): Int? {
        val values = Regex("""\d{2,3}""").findAll(brewTemp).mapNotNull { it.value.toIntOrNull() }
            .filter { it in 80..100 }.toList()
        if (values.isEmpty()) return null
        return (values.min() + values.max() + 1) / 2
    }

    /** The roaster's ratio as water per gram (16.0 for "1:16", 16.0 for "15:240"), or null. */
    fun suggestedRatio(): Double? {
        val numbers = Regex("""\d+(?:[.,]\d+)?""").findAll(brewRatio)
            .mapNotNull { it.value.replace(',', '.').toDoubleOrNull() }.toList()
        val ratio = when {
            numbers.size >= 2 && numbers[0] > 1.0 -> numbers[1] / numbers[0]  // "15:240" or "15 g / 240 ml"
            numbers.size >= 2 -> numbers[1]                                      // "1:16"
            numbers.size == 1 -> numbers[0]                                      // "16"
            else -> return null
        }
        return ratio.takeIf { it in 10.0..20.0 }?.let { (it * 10).toLong() / 10.0 }
    }

    /** "92 °C · 1:16" from what the roaster gave, or null when they gave neither. */
    fun clueText(): String? {
        val parts = listOfNotNull(
            suggestedTemp()?.let { "$it °C" },
            suggestedRatio()?.let { "1:" + if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
        )
        return parts.joinToString(" · ").ifBlank { null }
    }

    fun daysSinceRoast(today: LocalDate = LocalDate.now()): Long? = runCatching {
        ChronoUnit.DAYS.between(LocalDate.parse(roastDate.trim()), today)
    }.getOrNull()?.takeIf { it in 0..365 }

    /** One line for the AI. */
    fun describe(): String {
        if (isEmpty) return "Unknown (no bag info)."
        val parts = mutableListOf<String>()
        displayName.takeIf { it.isNotBlank() }?.let { parts += it }
        origin.takeIf { it.isNotBlank() }?.let { parts += "origin: $it" }
        process.takeIf { it.isNotBlank() }?.let { parts += "process: $it" }
        variety.takeIf { it.isNotBlank() }?.let { parts += "variety: $it" }
        roastLevel.takeIf { it.isNotBlank() }?.let { parts += "roast on the bag: $it" }
        tastingNotes.takeIf { it.isNotBlank() }?.let { parts += "roaster's tasting notes: $it" }
        daysSinceRoast()?.let { parts += "roasted $it days ago" }
        return parts.joinToString("; ")
    }

    /**
     * The process preset for these beans. The text decides first, because blends list
     * several processes and the fermented one sets the brew ("Washed; Natural; Hybrid
     * Anaerobic Natural" is Anaerobic Natural, not Washed). The label reading's pick
     * is used only when the text matches nothing.
     */
    fun preset(processes: List<CoffeeProcess>): CoffeeProcess? =
        matchProcess(process, processes)
            ?: processes.firstOrNull { presetName.isNotBlank() && it.processName.equals(presetName.trim(), ignoreCase = true) }

    /** The saved-bean form. [processes] are the app's process presets. */
    fun toCoffeeBean(processes: List<CoffeeProcess>, fallbackRoast: String, id: Int = 0): CoffeeBean {
        val preset = preset(processes)
        val notes = listOf(
            variety.takeIf { it.isNotBlank() }?.let { "Variety: $it" },
            process.takeIf { it.isNotBlank() && preset?.processName?.equals(it, ignoreCase = true) != true }?.let { "Process: $it" },
            tastingNotes.takeIf { it.isNotBlank() },
            roastDate.takeIf { it.isNotBlank() }?.let { "Roasted $it" }
        ).filterNotNull().joinToString(" · ")
        return CoffeeBean(
            id = id,
            name = displayName.ifBlank { "Ez Brew bean" },
            origin = origin.ifBlank { "Unknown" },
            processId = preset?.id ?: 0,
            processName = preset?.processName ?: process.ifBlank { "Unknown" },
            roastLevel = roastLevelLabel(roastLevel).ifBlank { fallbackRoast },
            notes = notes.ifBlank { null },
            restingDays = preset?.restingDays
        )
    }

    companion object {
        fun from(bean: CoffeeBean): BeanInfo = BeanInfo(
            name = bean.name,
            origin = bean.origin.takeUnless { it.equals("Process", ignoreCase = true) || it.equals("Unknown", ignoreCase = true) }.orEmpty(),
            process = bean.processName,
            presetName = bean.processName,
            roastLevel = bean.roastLevel,
            tastingNotes = tastingNotesFrom(bean.notes),
            savedId = bean.id
        )

        /**
         * The roaster's tasting notes inside a saved bean's notes. Ez Brew saves
         * "Variety: … · Process: … · <notes> · Roasted …"; a bean typed in the cheat
         * sheet has free text, which is read as the notes.
         */
        fun tastingNotesFrom(notes: String?): String =
            notes.orEmpty().split(" · ")
                .map { it.trim() }
                .filterNot { it.isBlank() || it.startsWith("Variety:") || it.startsWith("Process:") || it.startsWith("Roasted ") }
                .joinToString(", ")

        /** "Candied Peach, Pink Grapefruit" → the notes one by one. */
        fun splitNotes(notes: String?): List<String> =
            notes.orEmpty().split(',', ';', '·', '/').map { it.trim() }.filter { it.isNotBlank() }.distinct()

        /**
         * The app's process preset that best fits free text from a bag. Fermented
         * styles win over the plain process they are built on ("anaerobic natural"
         * is not just "natural"). Null when nothing fits.
         */
        fun matchProcess(text: String, processes: List<CoffeeProcess>): CoffeeProcess? {
            val key = text.lowercase(Locale.ROOT)
            if (key.isBlank()) return null
            processes.firstOrNull { it.processName.equals(text.trim(), ignoreCase = true) }?.let { return it }
            val anaerobic = "anaerob" in key || "carbonic" in key
            val wantedId = when {
                anaerobic && "natural" in key -> 5
                // Yeast, wine, koji or lacto in the name means a co-fermented or infused lot, whatever its base process.
                listOf("infus", "co-ferment", "coferment", "co ferment", "mosto", "thermal shock", "yeast", "wine", "koji", "lacto")
                    .any { it in key } -> 8
                anaerobic -> 4
                "wet hull" in key || "giling basah" in key || "semi-wash" in key -> 6
                "honey" in key -> 2
                "natural" in key || "dry process" in key -> 3
                "wash" in key -> 1
                else -> null
            }
            return wantedId?.let { id -> processes.firstOrNull { it.id == id } }
        }

        /** Saved beans use Light / Medium / Dark. */
        fun roastLevelLabel(raw: String): String {
            val key = raw.lowercase(Locale.ROOT)
            return when {
                key.isBlank() -> ""
                "dark" in key || "espresso" in key -> "Dark"
                "light" in key || "filter" in key || "nordic" in key -> "Light"
                else -> "Medium"
            }
        }
    }
}

/** What the person wants more of in the cup. Shapes the AI recipe and the on-device one. */
enum class EzTaste(
    val label: String,
    val description: String,
    /** How it shows on the brew screen. Clean has no profile of its own there. */
    val profile: TargetProfile,
    /** On-device recipe: Comandante clicks, °C, and ratio points. */
    val clickShift: Int,
    val tempShift: Int,
    val ratioShift: Double,
    /** What the AI is told this target means. */
    val brief: String
) {
    SWEET(
        "Sweeter", "More sweetness and a rounder body", TargetProfile.SWEET,
        clickShift = -2, tempShift = 1, ratioShift = -0.5,
        brief = "more sweetness and body: a little finer, slightly hotter, slightly stronger, full extraction without bitterness"
    ),
    CLEAN(
        "Clean", "Clarity and a light, tea-like finish", TargetProfile.BALANCED,
        clickShift = 1, tempShift = 0, ratioShift = 0.5,
        brief = "clarity and a clean finish: a touch coarser, gentle low-agitation pours, a little more water, avoid fines and over-extraction"
    ),
    BALANCED(
        "Balanced", "Even, nothing sticks out", TargetProfile.BALANCED,
        clickShift = 0, tempShift = 0, ratioShift = 0.0,
        brief = "balance: middle-of-the-road extraction where sweetness, acidity and body sit evenly"
    ),
    SOUR(
        "Brighter / sour", "More acidity up front", TargetProfile.MORE_ACIDITY,
        clickShift = 2, tempShift = -1, ratioShift = 0.5,
        brief = "more acidity and brightness: a bit coarser, about 1 °C cooler, a little more water, stop before the bitter end"
    )
}
