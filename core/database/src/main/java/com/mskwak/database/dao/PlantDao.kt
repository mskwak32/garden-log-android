package com.mskwak.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.MapColumn
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mskwak.database.entity.PlantEntity
import com.mskwak.database.entity.PlantWithWatering
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface PlantDao {
    @Query("SELECT * FROM plant")
    suspend fun getAllPlants(): List<PlantEntity>

    @Query("UPDATE plant SET lastWateringDate = :date WHERE id = :plantId")
    suspend fun updateLastWateringDate(plantId: Int, date: LocalDate)

    @Insert
    suspend fun insertPlant(plantEntity: PlantEntity): Long

    @Update
    suspend fun updatePlant(plantEntity: PlantEntity)

    @Delete
    suspend fun deletePlant(plantEntity: PlantEntity)

    @Transaction
    @Query("SELECT * FROM plant")
    fun observePlantsWithWatering(): Flow<List<PlantWithWatering>>

    @Transaction
    @Query("SELECT * FROM plant WHERE id = :id")
    fun observePlantWithWatering(id: Int): Flow<PlantWithWatering?>

    @Transaction
    @Query("SELECT * FROM plant WHERE id = :id")
    suspend fun getPlantWithWatering(id: Int): PlantWithWatering?

    @Query("SELECT * FROM plant")
    fun getPlants(): Flow<List<PlantEntity>>

    @Query("SELECT * FROM plant WHERE id = :id")
    fun getPlantFlow(id: Int): Flow<PlantEntity?>

    @Query("SELECT * FROM plant WHERE id = :id")
    suspend fun getPlant(id: Int): PlantEntity?

    @Query("UPDATE plant SET watering_alarm_isActive = :isActive WHERE id = :plantId")
    suspend fun updateWateringAlarmActivation(isActive: Boolean, plantId: Int)

    @Query("SELECT name FROM plant WHERE id = :plantId")
    suspend fun getPlantName(plantId: Int): String?

    @Query("SELECT id AS plantId, name AS plantName FROM plant")
    suspend fun getPlantNames(): Map<
            @MapColumn(columnName = "plantId") Int,
            @MapColumn(columnName = "plantName") String>

    @Query("SELECT id AS plantId, watering_alarm_isActive AS alarmActivation FROM plant")
    suspend fun getPlantIdsWithAlarmActivation(): Map<
            @MapColumn(columnName = "plantId") Int,
            @MapColumn(columnName = "alarmActivation") Boolean>

    @Query("UPDATE plant SET harvestDate = :harvestDate, harvestMemo = :harvestMemo WHERE id = :plantId")
    suspend fun updateHarvestStatus(harvestDate: LocalDate?, harvestMemo: String?, plantId: Int)

    @Query("SELECT id FROM plant")
    suspend fun getAllPlantIds(): List<Int>
}
