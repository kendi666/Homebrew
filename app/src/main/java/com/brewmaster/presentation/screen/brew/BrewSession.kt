package com.brewmaster.presentation.screen.brew

import com.brewmaster.domain.model.BrewCalculation
import com.brewmaster.domain.model.CoffeeBean
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.PersonalRecipe
import com.brewmaster.domain.model.TargetProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BeanBrewStart(
    val techniqueId: String,
    val grindSize: GrindSize,
    val tempMin: Int,
    val tempMax: Int,
    val dial: String? = null,
    val grinderId: String? = null,
    /** A grinder that is not on the dial wheel (Sculptor 078, Guerrero), with its setting as text. */
    val otherGrinder: String? = null,
    val otherSetting: String? = null,
    /** Water per gram of coffee the recipe was worked out for. Null keeps the method's own ratio. */
    val ratio: Double? = null,
    /** The taste target, shown on the brew screen. The recipe numbers already include it. */
    val targetProfile: TargetProfile? = null,
    /** The beans, so the brew screen and the journal carry their name and process. */
    val bean: CoffeeBean? = null,
    /** The dripper chosen in Ez Brew, for the journal. */
    val dripperName: String? = null,
    /** The water chosen in Ez Brew, for the journal. */
    val waterName: String? = null,
    /** Coffee dose in g the recipe was worked out for. Null keeps the brew screen's dose. */
    val dose: Double? = null
)

object BrewSession {
    var currentCalculation: BrewCalculation? = null

    private val _pendingRecipe = MutableStateFlow<PersonalRecipe?>(null)
    val pendingRecipe: StateFlow<PersonalRecipe?> = _pendingRecipe.asStateFlow()

    // B4: setter still works from MainActivity / recipe list; Dashboard collects the flow.
    var selectedRecipe: PersonalRecipe?
        get() = _pendingRecipe.value
        set(value) { _pendingRecipe.value = value }

    private val _pendingBean = MutableStateFlow<BeanBrewStart?>(null)
    val pendingBean: StateFlow<BeanBrewStart?> = _pendingBean.asStateFlow()

    var selectedBeanPlan: BeanBrewStart?
        get() = _pendingBean.value
        set(value) { _pendingBean.value = value }
}
