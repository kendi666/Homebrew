package com.brewmaster.domain.gear

/**
 * Brew water. The ppm figures are the ones the cheat sheet already shows: maker
 * claims for Amidis and Cleo, published meter readings (which vary by batch and
 * spring) for the others. A TDS meter says nothing about hardness or alkalinity.
 */
data class Water(
    val id: String,
    val name: String,
    /** Lowest and highest TDS seen, in ppm. Null when unknown. */
    val ppmLow: Int?,
    val ppmHigh: Int?,
    /** Where the number comes from, said plainly. */
    val source: String
) {
    val ppmText: String
        get() = when {
            ppmLow == null || ppmHigh == null -> "TDS unknown"
            ppmLow == ppmHigh -> "about $ppmLow ppm"
            else -> "$ppmLow–$ppmHigh ppm"
        }

    /** One line for the AI, measured against the SCA water target. */
    fun describe(): String {
        val verdict = when {
            ppmHigh == null -> "mineral content unknown"
            ppmHigh < 30 -> "very low in minerals, far below the SCA 75–250 ppm range: tends to extract flat and thin"
            ppmLow != null && ppmLow > 250 -> "above the SCA 75–250 ppm range: minerals can mute acidity and add harshness"
            ppmHigh > 250 -> "around or above the top of the SCA 75–250 ppm range depending on the batch: can mute acidity"
            else -> "inside the SCA 75–250 ppm range (target 150)"
        }
        return "$name, $ppmText ($source), $verdict; hardness and alkalinity not known"
    }
}

object Waters {
    const val CUSTOM_ID = "custom_ppm"

    val ALL: List<Water> = listOf(
        Water("amidis", "Amidis", 0, 0, "maker's claim, distilled"),
        Water("cleo", "Cleo", 0, 10, "maker's claim, under 10 ppm"),
        Water("nestle_pure_life", "Nestlé Pure Life", 59, 140, "three published readings"),
        Water("aqua", "Aqua", 63, 162, "three published readings, 19 springs"),
        Water("le_minerale", "Le Minerale", 173, 388, "three published readings"),
        Water("pristine", "Pristine", 207, 207, "one reading, given by the owner"),
        Water("filtered_tap", "Filtered tap water", null, null, "not measured")
    )

    /** A water with a ppm the person measured or knows. */
    fun custom(ppm: Int): Water = Water(CUSTOM_ID, "My water ($ppm ppm)", ppm, ppm, "measured by the person")

    fun byId(id: String?, customPpm: Int? = null): Water? = when {
        id == null -> null
        id == CUSTOM_ID -> customPpm?.let(::custom)
        else -> ALL.firstOrNull { it.id == id }
    }

    /** The catalogue entry a saved name refers to, for journal entries. */
    fun byName(name: String?): Water? {
        val key = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        ALL.firstOrNull { it.name.equals(key, ignoreCase = true) }?.let { return it }
        val ppm = Regex("""\((\d{1,4}) ppm\)""").find(key)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return custom(ppm)
    }
}
