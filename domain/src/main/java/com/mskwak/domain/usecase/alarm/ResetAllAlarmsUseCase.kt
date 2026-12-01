package com.mskwak.domain.usecase.alarm

import com.mskwak.domain.repository.PlantRepository
import com.mskwak.domain.repository.PlantTaskRepository
import com.mskwak.domain.usecase.task.SetPlantTaskAlarmUseCase
import com.mskwak.domain.usecase.watering.SetWateringAlarmUseCase

class ResetAllAlarmsUseCase(
    private val plantRepository: PlantRepository,
    private val plantTaskRepository: PlantTaskRepository,
    private val setWateringAlarmUseCase: SetWateringAlarmUseCase,
    private val setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
) {
    suspend operator fun invoke() {
        plantRepository.getPlantIdsWithAlarmActivation().forEach { (plantId, isActive) ->
            if (isActive) setWateringAlarmUseCase(plantId, true)
        }
        plantTaskRepository.getActiveAlarmTaskIds().forEach { setPlantTaskAlarmUseCase(it, true) }
    }
}
