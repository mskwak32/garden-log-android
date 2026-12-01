package com.mskwak.domain.usecase.backup

import com.mskwak.domain.repository.BackupRepository

class ClearBackupResultUseCase(
    private val backupRepository: BackupRepository
) {
    operator fun invoke() = backupRepository.clearResult()
}
