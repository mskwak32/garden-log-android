package com.mskwak.domain.model

enum class BackupTaskKind { EXPORT, IMPORT }

enum class BackupError { CORRUPTED, NEWER_VERSION, NOT_ENOUGH_SPACE, UNKNOWN }

sealed interface BackupProgress {
    data object Idle : BackupProgress

    /** total이 null이면 비율을 모름. IMPORT는 바이트, EXPORT는 파일 개수 기준. */
    data class Running(val kind: BackupTaskKind, val done: Long, val total: Long?) : BackupProgress

    data object ExportDone : BackupProgress

    /** 가져오기 준비 완료. 앱을 다시 시작하면 적용된다. */
    data object RestoreReady : BackupProgress

    data class Failed(val kind: BackupTaskKind, val error: BackupError) : BackupProgress
}
