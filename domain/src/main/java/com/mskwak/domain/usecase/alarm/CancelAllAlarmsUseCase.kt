package com.mskwak.domain.usecase.alarm

import com.mskwak.domain.repository.PlantRepository
import com.mskwak.domain.repository.PlantTaskAlarmRepository
import com.mskwak.domain.repository.PlantTaskRepository
import com.mskwak.domain.repository.WateringAlarmRepository

class CancelAllAlarmsUseCase(
    private val plantRepository: PlantRepository,
    private val plantTaskRepository: PlantTaskRepository,
    private val wateringAlarmRepository: WateringAlarmRepository,
    private val plantTaskAlarmRepository: PlantTaskAlarmRepository
) {
    suspend operator fun invoke() {
        plantRepository.getAllPlantIds().forEach { wateringAlarmRepository.cancelWateringAlarm(it) }
        plantTaskRepository.getAllTaskIds().forEach { plantTaskAlarmRepository.cancelTaskAlarm(it) }
    }
}
