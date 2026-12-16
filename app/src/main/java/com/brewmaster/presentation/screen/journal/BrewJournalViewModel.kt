package com.brewmaster.presentation.screen.journal

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.brewmaster.data.AiKeyStore
import com.brewmaster.domain.coach.BrewFeedbackClient
import com.brewmaster.domain.coach.BrewResult
import com.brewmaster.domain.coach.FeedbackOutcome
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.model.BrewTechnique
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.usecase.DeleteBrewLogUseCase
import com.brewmaster.domain.coach.Calibration
import com.brewmaster.domain.model.CoffeeBean
import com.brewmaster.domain.roast.BeanInfo
import com.brewmaster.domain.usecase.GetBeansUseCase
import com.brewmaster.domain.usecase.GetBrewLogsUseCase
import com.brewmaster.domain.usecase.GetTechniquesUseCase
import com.brewmaster.domain.usecase.SaveBrewLogUseCase
import com.brewmaster.domain.usecase.SaveBrewResultUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BrewJournalUiState(
    val logs: List<BrewLog> = emptyList(),
    /** Saved beans, for the roaster's tasting notes of an entry. */
    val beans: List<CoffeeBean> = emptyList(),
    val isLoading: Boolean = true,
    val techniques: List<BrewTechnique> = emptyList(),
    val techniqueNames: Map<String, String> = emptyMap(),
    val showAddDialog: Boolean = false,
    val logPendingDeletion: BrewLog? = null,
    /** The entry whose refractometer result is being entered. */
    val resultFor: BrewLog? = null,
    /** Entries waiting for next-brew advice. */
    val adviceLoading: Set<Int> = emptySet(),
    /** Why OpenAI gave no advice for an entry, when the on-device rule was used instead. */
    val adviceFallbackReason: Map<Int, String> = emptyMap(),
    /** Show only this bean's brews, oldest change first to read: its calibration. Null shows all. */
    val beanFilter: String? = null
) {
    val averageRating: Double?
        get() = logs.takeIf { it.isNotEmpty() }?.map { it.rating }?.average()
}

@HiltViewModel
class BrewJournalViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveBrewResultUseCase: SaveBrewResultUseCase,
    private val getBrewLogsUseCase: GetBrewLogsUseCase,
    private val saveBrewLogUseCase: SaveBrewLogUseCase,
    private val deleteBrewLogUseCase: DeleteBrewLogUseCase,
    private val getTechniquesUseCase: GetTechniquesUseCase,
    getBeans: GetBeansUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrewJournalUiState())
    val uiState: StateFlow<BrewJournalUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { getBeans().collect { beans -> _uiState.update { it.copy(beans = beans) } } }
    }

    /** The roaster's tasting notes for an entry's bean, one by one. Empty when unknown. */
    fun roasterNotes(log: BrewLog): List<String> {
        val bean = _uiState.value.beans.firstOrNull { Calibration.sameBean(log, it.name) } ?: return emptyList()
        return BeanInfo.splitNotes(BeanInfo.tastingNotesFrom(bean.notes))
    }

    init {
        val techniques = getTechniquesUseCase()
        _uiState.update {
            it.copy(
                techniques = techniques,
                techniqueNames = techniques.associate { t -> t.id to t.name }
            )
        }
        viewModelScope.launch {
            getBrewLogsUseCase().collect { logs ->
                _uiState.update { it.copy(logs = logs, isLoading = false) }
            }
        }
    }

    fun openAddDialog() {
        _uiState.update { it.copy(showAddDialog = true) }
    }

    fun dismissAddDialog() {
        _uiState.update { it.copy(showAddDialog = false) }
    }

    fun saveLog(
        beanName: String,
        techniqueId: String,
        grindSize: GrindSize,
        ratio: Double,
        coffeeWeight: Double,
        isIce: Boolean,
        rating: Int,
        notes: String?
    ) {
        viewModelScope.launch {
            saveBrewLogUseCase(
                BrewLog(
                    beanName = beanName.ifBlank { "Untitled" },
                    techniqueId = techniqueId,
                    processId = 0,
                    grindSize = grindSize,
                    ratio = ratio,
                    coffeeWeight = coffeeWeight,
                    isIce = isIce,
                    tempUsed = null,
                    rating = rating.coerceIn(1, 5),
                    notes = notes?.ifBlank { null },
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        _uiState.update { it.copy(showAddDialog = false) }
    }

    fun requestDeleteLog(log: BrewLog) {
        _uiState.update { it.copy(logPendingDeletion = log) }
    }

    fun cancelDeleteLog() {
        _uiState.update { it.copy(logPendingDeletion = null) }
    }

    fun confirmDeleteLog() {
        val target = _uiState.value.logPendingDeletion ?: return
        viewModelScope.launch {
            deleteBrewLogUseCase(target.id)
        }
        _uiState.update { it.copy(logPendingDeletion = null) }
    }

    // ------------------------------------------------------------ refractometer result

    fun setBeanFilter(name: String?) {
        _uiState.update { it.copy(beanFilter = name?.takeIf { n -> n.isNotBlank() }) }
    }

    fun openResult(log: BrewLog) {
        _uiState.update { it.copy(resultFor = log) }
    }

    fun dismissResult() {
        _uiState.update { it.copy(resultFor = null) }
    }

    /** Saves the result and the corrected details. Old advice is cleared: it was for the old numbers. */
    fun saveResult(
        log: BrewLog,
        tds: Double?,
        beverageWeight: Double?,
        tempUsed: Int?,
        grinderName: String?,
        grinderSetting: String?,
        brewTimeSec: Int?,
        notes: String?,
        dripper: String?,
        water: String?
    ) {
        val updated = log.copy(
            dripper = dripper?.trim()?.ifBlank { null },
            water = water?.trim()?.ifBlank { null },
            tds = tds,
            beverageWeight = beverageWeight,
            tempUsed = tempUsed,
            grinderName = grinderName?.trim()?.ifBlank { null },
            grinderSetting = grinderSetting?.trim()?.ifBlank { null },
            brewTimeSec = brewTimeSec,
            notes = notes?.trim()?.ifBlank { null },
            nextBrewAdvice = null
        )
        viewModelScope.launch { saveBrewResultUseCase(updated) }
        _uiState.update { it.copy(resultFor = null, adviceFallbackReason = it.adviceFallbackReason - log.id) }
    }

    // ------------------------------------------------------------ next-brew advice

    /**
     * One change for the next brew. OpenAI when a key is saved; the on-device rule
     * when there is no key or the call fails, with the reason shown on the card.
     */
    fun askNextBrew(log: BrewLog) {
        val state = _uiState.value
        // A TDS reading or a taste note is enough: calibration works by taste alone too.
        if (log.extractionPercent == null && log.notes.isNullOrBlank()) {
            _uiState.update { it.copy(adviceFallbackReason = it.adviceFallbackReason + (log.id to "Add how the cup tasted (or a TDS reading) first.")) }
            return
        }
        if (log.id in state.adviceLoading) return
        val key = AiKeyStore.read(context)
        val names = state.techniqueNames
        val techniqueName = names[log.techniqueId] ?: log.techniqueId
        // Earlier entries only help when they are the same beans; "Untitled" says nothing.
        val history = if (log.beanName.equals("Untitled", ignoreCase = true)) {
            emptyList()
        } else {
            state.logs.filter { it.beanName.trim().equals(log.beanName.trim(), ignoreCase = true) }
        }
        _uiState.update { it.copy(adviceLoading = it.adviceLoading + log.id) }
        viewModelScope.launch {
            val outcome = if (key.isBlank()) {
                FeedbackOutcome(null, "API key is empty.")
            } else {
                withContext(Dispatchers.IO) {
                    BrewFeedbackClient.nextBrew(key, log, techniqueName, history, names)
                }
            }
            val text = (outcome.advice ?: BrewResult.localAdvice(log)?.let { "On-device · $it" })
                ?.let { "$it\n${BrewResult.basis(log)}" }
            if (text == null && outcome.error != null) {
                // Neither OpenAI nor the taste rules had an answer: say why on the card.
                _uiState.update { it.copy(adviceLoading = it.adviceLoading - log.id, adviceFallbackReason = it.adviceFallbackReason + (log.id to outcome.error)) }
                return@launch
            }
            if (text != null) saveBrewResultUseCase.saveAdvice(log.id, text)
            _uiState.update {
                val reasons = if (outcome.advice == null && outcome.error != null) {
                    it.adviceFallbackReason + (log.id to outcome.error)
                } else {
                    it.adviceFallbackReason - log.id
                }
                it.copy(adviceLoading = it.adviceLoading - log.id, adviceFallbackReason = reasons)
            }
        }
    }
}
