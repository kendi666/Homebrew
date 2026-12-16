package com.brewmaster.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.brewmaster.data.local.entity.BrewLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BrewLogDao {

    @Query("SELECT * FROM brew_logs ORDER BY created_at DESC")
    fun getAll(): Flow<List<BrewLogEntity>>

    @Insert
    suspend fun insert(log: BrewLogEntity): Long

    @Query("DELETE FROM brew_logs WHERE id = :id")
    suspend fun deleteById(id: Int)

    /** Refractometer result and the details people correct after the brew. Clears old advice. */
    @Query(
        "UPDATE brew_logs SET tds = :tds, beverage_weight = :beverageWeight, " +
            "grinder_name = :grinderName, grinder_setting = :grinderSetting, " +
            "brew_time_sec = :brewTimeSec, temp_used = :tempUsed, notes = :notes, dripper = :dripper, water = :water, " +
            "next_brew_advice = NULL WHERE id = :id"
    )
    suspend fun updateResult(
        id: Int,
        tds: Double?,
        beverageWeight: Double?,
        grinderName: String?,
        grinderSetting: String?,
        brewTimeSec: Int?,
        tempUsed: Int?,
        notes: String?,
        dripper: String?,
        water: String?
    )

    @Query("UPDATE brew_logs SET next_brew_advice = :advice WHERE id = :id")
    suspend fun updateAdvice(id: Int, advice: String?)
}
