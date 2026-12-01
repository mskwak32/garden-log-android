package com.mskwak.domain.usecase.backup

import com.mskwak.domain.repository.BackupRepository
import com.mskwak.domain.usecase.alarm.CancelAllAlarmsUseCase

class PrepareRestoreUseCase(
    private val backupRepository: BackupRepository,
    private val cancelAllAlarmsUseCase: CancelAllAlarmsUseCase
) {
    operator fun invoke(uri: String) {
        // 검증 통과 후 마커를 쓰기 직전에 알람을 취소
        backupRepository.startPrepareRestore(uri) { cancelAllAlarmsUseCase() }
    }
}
