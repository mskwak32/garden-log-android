package com.mskwak.domain.usecase.backup

import com.mskwak.domain.model.BackupProgress
import com.mskwak.domain.repository.BackupRepository
import kotlinx.coroutines.flow.StateFlow

class GetBackupProgressUseCase(
    private val backupRepository: BackupRepository
) {
    operator fun invoke(): StateFlow<BackupProgress> = backupRepository.progress
}
