package com.mskwak.domain.usecase.backup

import com.mskwak.domain.repository.BackupRepository

class ExportBackupUseCase(
    private val backupRepository: BackupRepository
) {
    operator fun invoke(uri: String) = backupRepository.startExport(uri)
}
