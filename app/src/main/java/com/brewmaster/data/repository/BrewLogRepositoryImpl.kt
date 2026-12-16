package com.brewmaster.data.repository

import com.brewmaster.data.local.dao.BrewLogDao
import com.brewmaster.data.local.entity.BrewLogEntity
import com.brewmaster.domain.model.BrewLog
import com.brewmaster.domain.model.GrindSize
import com.brewmaster.domain.repository.BrewLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class BrewLogRepositoryImpl @Inject constructor(
    private val brewLogDao: BrewLogDao
) : BrewLogRepository {

    override fun getAllLogs(): Flow<List<BrewLog>> {
        return brewLogDao.getAll().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun saveLog(log: BrewLog): Long {
        return brewLogDao.insert(log.toEntity())
    }

    override suspend fun deleteLog(id: Int) {
        brewLogDao.deleteById(id)
    }

    override suspend fun saveResult(log: BrewLog) {
        brewLogDao.updateResult(
            id = log.id,
            tds = log.tds,
            beverageWeight = log.beverageWeight,
            grinderName = log.grinderName,
            grinderSetting = log.grinderSetting,
            brewTimeSec = log.brewTimeSec,
            tempUsed = log.tempUsed,
            notes = log.notes,
            dripper = log.dripper,
            water = log.water
        )
    }

    override suspend fun saveAdvice(id: Int, advice: String?) {
        brewLogDao.updateAdvice(id, advice)
    }

    private fun BrewLogEntity.toDomain(): BrewLog {
        return BrewLog(
            id = id,
            beanName = beanName,
            techniqueId = techniqueId,
            processId = processId,
            grindSize = GrindSize.fromStored(grindSize),
            ratio = ratio,
            coffeeWeight = coffeeWeight,
            isIce = isIce,
            tempUsed = tempUsed,
            rating = rating,
            notes = notes,
            createdAt = createdAt,
            grinderName = grinderName,
            grinderSetting = grinderSetting,
            brewTimeSec = brewTimeSec,
            tds = tds,
            beverageWeight = beverageWeight,
            nextBrewAdvice = nextBrewAdvice,
            dripper = dripper,
            water = water
        )
    }

    private fun BrewLog.toEntity(): BrewLogEntity {
        return BrewLogEntity(
            id = id,
            beanName = beanName,
            techniqueId = techniqueId,
            processId = processId,
            grindSize = grindSize.name,
            ratio = ratio,
            coffeeWeight = coffeeWeight,
            isIce = isIce,
            tempUsed = tempUsed,
            rating = rating,
            notes = notes,
            createdAt = createdAt,
            grinderName = grinderName,
            grinderSetting = grinderSetting,
            brewTimeSec = brewTimeSec,
            tds = tds,
            beverageWeight = beverageWeight,
            nextBrewAdvice = nextBrewAdvice,
            dripper = dripper,
            water = water
        )
    }
}
