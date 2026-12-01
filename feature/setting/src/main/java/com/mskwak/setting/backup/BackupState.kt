package com.mskwak.setting.backup

import androidx.compose.runtime.Immutable
import com.mskwak.common_ui.ViewEffect
import com.mskwak.common_ui.ViewEvent
import com.mskwak.common_ui.ViewState
import com.mskwak.domain.model.BackupProgress

@Immutable
data class BackupState(
    val progress: BackupProgress = BackupProgress.Idle,
    val isImportConfirmVisible: Boolean = false
) : ViewState

sealed interface BackupEvent : ViewEvent {
    data object BackClick : BackupEvent
    data object ExportClick : BackupEvent
    data object ImportClick : BackupEvent
    data object ImportConfirm : BackupEvent
    data object ImportDismiss : BackupEvent
    data class ExportUriSelected(val uri: String) : BackupEvent
    data class ImportUriSelected(val uri: String) : BackupEvent

    /** 오류 다이얼로그 확인 */
    data object ResultConfirm : BackupEvent
}

sealed interface BackupEffect : ViewEffect {
    data object NavigateBack : BackupEffect
    data class LaunchExportPicker(val fileName: String) : BackupEffect
    data object LaunchImportPicker : BackupEffect
    data object ShowExportDoneToast : BackupEffect
}
