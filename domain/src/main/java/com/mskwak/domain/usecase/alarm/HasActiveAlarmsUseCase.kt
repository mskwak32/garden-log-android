package com.mskwak.domain.usecase.alarm

import com.mskwak.domain.repository.PlantRepository
import com.mskwak.domain.repository.PlantTaskRepository

class HasActiveAlarmsUseCase(
    private val plantRepository: PlantRepository,
    private val plantTaskRepository: PlantTaskRepository
) {
    suspend operator fun invoke(): Boolean =
        plantRepository.getPlantIdsWithAlarmActivation().values.any { it } ||
            plantTaskRepository.getActiveAlarmTaskIds().isNotEmpty()
}
