package com.brewmaster.presentation.screen.brew

import com.brewmaster.domain.model.BrewCalculation
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.model.PersonalRecipe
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
    val otherSetting: String? = null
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
