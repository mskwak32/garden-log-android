package com.mskwak.domain.repository

import com.mskwak.domain.model.BackupProgress
import kotlinx.coroutines.flow.StateFlow

interface BackupRepository {
    /** 앱 범위 진행 상태. 화면이 다시 만들어져도 유지된다. */
    val progress: StateFlow<BackupProgress>

    /** 앱 범위에서 실행. Running 중이면 무시. */
    fun startExport(uri: String)

    /** 검증까지 통과하면 beforeCommit을 실행한 뒤 복원 예약 마커를 쓴다. Running 중이면 무시. */
    fun startPrepareRestore(uri: String, beforeCommit: suspend () -> Unit)

    /** 결과 상태(ExportDone/Failed)를 Idle로 되돌린다. RestoreReady는 유지. */
    fun clearResult()
}
