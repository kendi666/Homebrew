package com.brewmaster.domain.gear

import java.util.Locale

/** How the dripper holds and drains the water. This, more than the brand, sets the recipe. */
enum class DripperType(val label: String, val brief: String) {
    CONICAL("Conical", "conical cone, single large hole, drains freely; grind and pour rate control the flow"),
    FLAT_BOTTOM("Flat-bottom", "flat bed with small holes; even extraction, a little slower than a fast cone"),
    WEDGE("Wedge", "trapezoid bed with one to three small holes; slow drain, more immersion-like"),
    VALVE("Immersion with valve", "steeps with the valve closed, drains when it opens")
}

enum class DripperFlow(val label: String) { FAST("Fast"), MEDIUM("Medium"), SLOW("Slow") }

/** How the water meets the coffee. Picked before the AI chooses a method. */
enum class BrewStyle(val label: String, val brief: String) {
    PERCOLATION("Percolation", "pour-over: water flows through the bed the whole time"),
    IMMERSION("Immersion / hybrid", "the coffee steeps with the outlet closed, then drains (Switch-style recipes)")
}

/**
 * A dripper from the catalogue. [percolation] means pour-over recipes work on it;
 * [valve] means it can hold water closed (Switch-style recipes).
 */
data class Dripper(
    val id: String,
    val name: String,
    val type: DripperType,
    val flow: DripperFlow,
    val percolation: Boolean = true,
    val valve: Boolean = false,
    /** Short fact the AI is told. Only well-known, uncontroversial facts. */
    val note: String = "",
    /** Dose the maker designed it for, in g. Null when not known. */
    val doseMin: Double? = null,
    val doseMax: Double? = null,
    /**
     * The name the AI is told. Collaboration names are left out: "× Matt Winton"
     * made the AI pick the Winton 5 Pour every time, whatever the beans or taste.
     */
    val aiName: String = name
) {
    /** "9–15 g" when the maker's dose range is known. */
    val doseText: String?
        get() = if (doseMin != null && doseMax != null) "${trim(doseMin)}–${trim(doseMax)} g" else null

    /** A dose outside the maker's range, as a warning; null when fine or unknown. */
    fun doseWarning(dose: Double): String? {
        val min = doseMin ?: return null
        val max = doseMax ?: return null
        return when {
            dose < min - 0.05 -> "$name is made for ${doseText}; ${trim(dose)} g is a thin bed that drains fast and extracts unevenly."
            dose > max + 0.05 -> "$name is made for ${doseText}; ${trim(dose)} g crowds it, drains slower and needs a coarser grind."
            else -> null
        }
    }

    private fun trim(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(java.util.Locale.US, "%.1f", value)

    /** The brew styles this dripper can do. */
    val styles: List<BrewStyle>
        get() = listOfNotNull(
            BrewStyle.PERCOLATION.takeIf { percolation },
            BrewStyle.IMMERSION.takeIf { valve }
        )

    /** One line for the AI: shape and flow, not who designed it. */
    fun describe(): String =
        "$aiName (${type.label.lowercase(Locale.US)}, ${flow.label.lowercase(Locale.US)} flow: ${type.brief}" +
            (if (note.isNotBlank()) "; $note" else "") + ")"
}

object Drippers {
    /** Recipes that steep with the outlet closed: immersion style, only on a dripper that can close. */
    val VALVE_METHODS = setOf("hario_switch_hybrid", "ryan_wibawa", "kasuya_devils")

    /**
     * The common drippers, plus one "Other" per type for anything not listed
     * (pick the shape; no typing). Kept to models whose shape is well known.
     */
    val ALL: List<Dripper> = listOf(
        Dripper("hario_v60", "Hario V60", DripperType.CONICAL, DripperFlow.FAST, note = "spiral ribs, one large hole"),
        Dripper("timemore_crystal_eye", "Timemore Crystal Eye", DripperType.CONICAL, DripperFlow.FAST, note = "V60-style cone"),
        Dripper(
            "timemore_vector_winton", "Timemore Vector × Matt Winton", DripperType.CONICAL, DripperFlow.FAST,
            note = "60° cone, one large open hole, three rib zones (stabilization, sealing, acceleration) built to " +
                "speed the drawdown and avoid late-stage stalls, six air vents at the rim, steel core with a double " +
                "wall (heats up fast), made for 10–18 g; a fast-flow test used 12.5 g washed at about 33 Comandante clicks; " +
                "with its immersion base it can also steep closed and then drain",
            doseMin = 10.0, doseMax = 18.0,
            valve = true,
            aiName = "Timemore Crystal Eye Vector"
        ),
        Dripper("origami", "Origami", DripperType.CONICAL, DripperFlow.FAST, note = "deep ribs; takes cone or wave filters"),
        Dripper("cafec_flower", "Cafec Flower", DripperType.CONICAL, DripperFlow.MEDIUM, note = "petal-shaped ribs"),
        Dripper("kono_meimon", "Kono Meimon", DripperType.CONICAL, DripperFlow.MEDIUM, note = "short ribs, slower than a V60"),
        Dripper("hario_mugen", "Hario Mugen", DripperType.CONICAL, DripperFlow.SLOW, note = "no ribs, made for one slow pour"),
        Dripper("chemex", "Chemex", DripperType.CONICAL, DripperFlow.SLOW, note = "thick bonded filter"),
        Dripper(
            "suji_sd1r", "Suji SD1R", DripperType.CONICAL, DripperFlow.FAST,
            note = "Indonesian hybrid semi-immersion cone (percolation + immersion), size 01 cone filter folded to 48° " +
                "with its ruler, rapid flow, made for small doses of about 9–15 g",
            doseMin = 9.0, doseMax = 15.0
        ),
        Dripper("kalita_wave", "Kalita Wave", DripperType.FLAT_BOTTOM, DripperFlow.MEDIUM, note = "wave filter, three holes"),
        Dripper("orea", "Orea", DripperType.FLAT_BOTTOM, DripperFlow.FAST, note = "open base, fast drain"),
        Dripper("april", "April Brewer", DripperType.FLAT_BOTTOM, DripperFlow.FAST),
        Dripper("fellow_stagg_x", "Fellow Stagg X", DripperType.FLAT_BOTTOM, DripperFlow.MEDIUM),
        Dripper(
            "timemore_b75", "Timemore B75", DripperType.FLAT_BOTTOM, DripperFlow.FAST,
            note = "75° walls, mostly open base and 20 ribs: fast drawdown, takes a touch finer grind than a " +
                "classic flat-bottom, best for 12–15 g, brews often finish around 2:00–2:30",
            doseMin = 12.0, doseMax = 15.0
        ),
        Dripper("kalita_102", "Kalita 101 / 102", DripperType.WEDGE, DripperFlow.SLOW, note = "three small holes"),
        Dripper("melitta", "Melitta", DripperType.WEDGE, DripperFlow.SLOW, note = "one small hole"),
        Dripper("hario_switch", "Hario Switch", DripperType.VALVE, DripperFlow.FAST, percolation = true, valve = true, note = "V60 cone with a valve; open it for pour-over"),
        Dripper("clever", "Clever Dripper", DripperType.VALVE, DripperFlow.SLOW, percolation = false, valve = true, note = "drains only when set on a cup"),
        Dripper("other_conical", "Other conical", DripperType.CONICAL, DripperFlow.MEDIUM),
        Dripper("other_flat", "Other flat-bottom", DripperType.FLAT_BOTTOM, DripperFlow.MEDIUM),
        Dripper("other_wedge", "Other wedge", DripperType.WEDGE, DripperFlow.SLOW),
        Dripper("other_valve", "Other with a valve", DripperType.VALVE, DripperFlow.MEDIUM, percolation = true, valve = true)
    )

    fun byId(id: String?): Dripper? = id?.let { key -> ALL.firstOrNull { it.id == key } }

    /** The catalogue entry a saved name refers to, for journal entries. */
    fun byName(name: String?): Dripper? {
        val key = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return ALL.firstOrNull { it.name.equals(key, ignoreCase = true) }
    }

    /**
     * Can this method be brewed on this dripper in this style? A chosen [style] keeps
     * only its own recipes (immersion = steep-and-drain recipes); no dripper means the
     * dripper puts no limit on it.
     */
    fun allows(dripper: Dripper?, methodId: String, style: BrewStyle? = null): Boolean {
        val immersionRecipe = methodId in VALVE_METHODS
        if (style == BrewStyle.IMMERSION && !immersionRecipe) return false
        if (style == BrewStyle.PERCOLATION && immersionRecipe) return false
        dripper ?: return true
        return if (immersionRecipe) dripper.valve else dripper.percolation
    }

    /** Fallback method for a dripper and style when the roast's usual one does not fit. */
    fun defaultMethod(dripper: Dripper?, style: BrewStyle? = null): String? = when {
        style == BrewStyle.IMMERSION -> "hario_switch_hybrid"
        dripper == null -> null
        !dripper.percolation -> "hario_switch_hybrid"
        dripper.type == DripperType.WEDGE -> "single_cup"
        else -> null
    }
}
