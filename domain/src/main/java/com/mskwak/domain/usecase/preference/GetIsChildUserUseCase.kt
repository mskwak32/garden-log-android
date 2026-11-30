package com.mskwak.domain.usecase.preference

import com.mskwak.domain.repository.UserPreferenceRepository
import kotlinx.coroutines.flow.Flow

class GetIsChildUserUseCase(
    private val userPreferenceRepository: UserPreferenceRepository
) {
    operator fun invoke(): Flow<Boolean> = userPreferenceRepository.isChildUser
}
