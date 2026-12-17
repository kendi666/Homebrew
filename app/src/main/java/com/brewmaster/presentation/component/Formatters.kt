package com.brewmaster.presentation.component

/** "92°C" when both ends match, "90–93°C" for a real range; [unit] " °C" keeps a space. */
fun tempRange(min: Int, max: Int, unit: String = "°C"): String =
    if (min == max) "$min$unit" else "$min–$max$unit"
