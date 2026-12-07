package com.brewmaster.domain.usecase

import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.repository.BrewLogRepository
import javax.inject.Inject

/** Writes the refractometer result (and corrected brew details) onto a journal entry. */
class SaveBrewResultUseCase @Inject constructor(
    private val repository: BrewLogRepository
) {
    suspend operator fun invoke(log: BrewLog) = repository.saveResult(log)

    suspend fun saveAdvice(id: Int, advice: String?) = repository.saveAdvice(id, advice)
}
