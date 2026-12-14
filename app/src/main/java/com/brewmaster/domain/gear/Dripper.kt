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
    /**
     * The name the AI is told. Collaboration names are left out: "× Matt Winton"
     * made the AI pick the Winton 5 Pour every time, whatever the beans or taste.
     */
    val aiName: String = name
) {
    /** One line for the AI: shape and flow, not who designed it. */
    fun describe(): String =
        "$aiName (${type.label.lowercase(Locale.US)}, ${flow.label.lowercase(Locale.US)} flow: ${type.brief}" +
            (if (note.isNotBlank()) "; $note" else "") + ")"
}

object Drippers {
    /** Recipes that need a closed valve: only on a valve dripper. */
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
                "wall (heats up fast), made for 10–18 g; a fast-flow test used 12.5 g washed at about 33 Comandante clicks",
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
                "with its ruler, rapid flow, made for small doses of about 9–15 g"
        ),
        Dripper("kalita_wave", "Kalita Wave", DripperType.FLAT_BOTTOM, DripperFlow.MEDIUM, note = "wave filter, three holes"),
        Dripper("orea", "Orea", DripperType.FLAT_BOTTOM, DripperFlow.FAST, note = "open base, fast drain"),
        Dripper("april", "April Brewer", DripperType.FLAT_BOTTOM, DripperFlow.FAST),
        Dripper("fellow_stagg_x", "Fellow Stagg X", DripperType.FLAT_BOTTOM, DripperFlow.MEDIUM),
        Dripper(
            "timemore_b75", "Timemore B75", DripperType.FLAT_BOTTOM, DripperFlow.FAST,
            note = "75° walls, mostly open base and 20 ribs: fast drawdown, takes a touch finer grind than a " +
                "classic flat-bottom, best for 12–15 g, brews often finish around 2:00–2:30"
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

    /** Can this method be brewed on this dripper? No dripper chosen: everything is allowed. */
    fun allows(dripper: Dripper?, methodId: String): Boolean {
        dripper ?: return true
        return if (methodId in VALVE_METHODS) dripper.valve else dripper.percolation
    }

    /** Fallback method for a dripper when the roast's usual one does not fit it. */
    fun defaultMethod(dripper: Dripper?): String? = when {
        dripper == null -> null
        !dripper.percolation -> "hario_switch_hybrid"
        dripper.type == DripperType.WEDGE -> "single_cup"
        else -> null
    }
}
