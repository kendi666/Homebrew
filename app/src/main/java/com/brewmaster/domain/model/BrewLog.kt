package com.brewmaster.domain.model

data class BrewLog(
    val id: Int = 0,
    val beanName: String,
    val techniqueId: String,
    val processId: Int,
    val grindSize: GrindSize,
    val ratio: Double,
    val coffeeWeight: Double,
    val isIce: Boolean,
    val tempUsed: Int? = null,
    val rating: Int,            // 1..5
    val notes: String? = null,
    val createdAt: Long,
    val grinderName: String? = null,
    val grinderSetting: String? = null,
    /** Clock time when Drawdown done was tapped. */
    val brewTimeSec: Int? = null,
    /** Refractometer reading of the finished cup, in %. */
    val tds: Double? = null,
    /** Weighed cup (the drink, not the water poured), in g. */
    val beverageWeight: Double? = null,
    /** The last next-brew suggestion for this log, as shown on the card. */
    val nextBrewAdvice: String? = null,
    /** Dripper name from the catalogue ("Hario V60"). */
    val dripper: String? = null,
    /** Water name from the catalogue ("Le Minerale", "My water (120 ppm)"). */
    val water: String? = null
) {
    /** Water poured, in g. */
    val waterWeight: Double get() = coffeeWeight * ratio

    /** Extraction yield in %: TDS × drink weight ÷ dose. Null until TDS and the cup are recorded. */
    val extractionPercent: Double?
        get() {
            val reading = tds ?: return null
            val cup = beverageWeight ?: return null
            if (coffeeWeight <= 0.0 || cup <= 0.0) return null
            return reading * cup / coffeeWeight
        }
}
