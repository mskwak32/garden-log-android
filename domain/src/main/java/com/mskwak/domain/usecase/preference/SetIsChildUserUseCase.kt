package com.mskwak.domain.usecase.preference

import com.mskwak.domain.repository.UserPreferenceRepository

class SetIsChildUserUseCase(
    private val userPreferenceRepository: UserPreferenceRepository
) {
    suspend operator fun invoke(value: Boolean) {
        userPreferenceRepository.setChildUser(value)
    }
}
