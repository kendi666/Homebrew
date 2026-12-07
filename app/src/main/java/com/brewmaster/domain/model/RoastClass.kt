package com.brewmaster.domain.model

/**
 * A roast class a person can brew from. A phone photo is not an Agtron meter,
 * so this is a class, not a number.
 */
enum class RoastClass(val label: String) {
    ESPRESSO("Espresso"),
    OMNI("Omni"),
    FILTER("Filter")
}

/**
 * Starting point for a class. The brew screen can still change every value.
 * Espresso grind is for a basket. Manual grind is what this app's methods use.
 */
data class RoastBrewPlan(
    val roast: RoastClass,
    val espressoGrind: GrindSize,
    val manualGrind: GrindSize,
    val manualGrindNote: String,
    val techniqueId: String,
    val techniqueName: String,
    val tempMin: Int,
    val tempMax: Int
)

fun planFor(roast: RoastClass): RoastBrewPlan = when (roast) {
    // Developed and soluble: cooler water, coarser filter grind, Kasuya 4:6.
    RoastClass.ESPRESSO -> RoastBrewPlan(
        roast = roast,
        espressoGrind = GrindSize.EXTRA_FINE,
        manualGrind = GrindSize.COARSE,
        manualGrindNote = "Medium–Coarse for a dripper. Starts at Coarse for Kasuya 4:6.",
        techniqueId = "kasuya_46",
        techniqueName = "Kasuya 4:6",
        tempMin = 90,
        tempMax = 92
    )
    // Sits between the two. Single Cup is the general method already in the app.
    RoastClass.OMNI -> RoastBrewPlan(
        roast = roast,
        espressoGrind = GrindSize.FINE,
        manualGrind = GrindSize.MEDIUM_FINE,
        manualGrindNote = "Fine for espresso, Medium-Fine for a dripper.",
        techniqueId = "single_cup",
        techniqueName = "Single Cup",
        tempMin = 92,
        tempMax = 96
    )
    // Less soluble: hotter water and a filter method. Hoffmann is already in the app.
    RoastClass.FILTER -> RoastBrewPlan(
        roast = roast,
        espressoGrind = GrindSize.FINE,
        manualGrind = GrindSize.MEDIUM_FINE,
        manualGrindNote = "Fine if you pull espresso. Medium-Fine for Hoffmann.",
        techniqueId = "hoffmann",
        techniqueName = "James Hoffmann",
        tempMin = 94,
        tempMax = 97
    )
}
