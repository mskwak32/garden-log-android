package com.mskwak.setting.backup

import androidx.lifecycle.viewModelScope
import com.mskwak.analytics.AnalyticsLogger
import com.mskwak.analytics.GardenEvent
import com.mskwak.common_ui.ViewEvent
import com.mskwak.common_ui.base.BaseViewModel
import com.mskwak.domain.model.BackupProgress
import com.mskwak.domain.usecase.backup.ClearBackupResultUseCase
import com.mskwak.domain.usecase.backup.ExportBackupUseCase
import com.mskwak.domain.usecase.backup.GetBackupProgressUseCase
import com.mskwak.domain.usecase.backup.PrepareRestoreUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val analyticsLogger: AnalyticsLogger,
    private val getBackupProgressUseCase: GetBackupProgressUseCase,
    private val exportBackupUseCase: ExportBackupUseCase,
    private val prepareRestoreUseCase: PrepareRestoreUseCase,
    private val clearBackupResultUseCase: ClearBackupResultUseCase
) : BaseViewModel<BackupState, BackupEvent, BackupEffect>() {

    init {
        analyticsLogger.log(GardenEvent.ScreenView("backup"))
        observeProgress()
    }

    override fun setInitialState(): BackupState = BackupState()

    // 진행 상태는 앱 범위 저장소가 들고 있으므로 State에 반영만 한다
    private fun observeProgress() {
        viewModelScope.launch {
            var previous: BackupProgress? = null
            getBackupProgressUseCase().collect { progress ->
                handleTransition(previous, progress)
                previous = progress
                setState { copy(progress = progress) }
            }
        }
    }

    // 이전 상태와 비교해 바뀐 순간에만 이벤트·토스트를 남긴다
    private fun handleTransition(previous: BackupProgress?, current: BackupProgress) {
        when (current) {
            BackupProgress.ExportDone -> {
                // 곧바로 Clear하므로 항상 한 번만 도달한다(화면이 없던 사이 끝난 경우 포함)
                analyticsLogger.log(GardenEvent.BackupExport)
                setEffect(BackupEffect.ShowExportDoneToast)
                clearBackupResultUseCase()
            }

            BackupProgress.RestoreReady -> {
                // 화면 재진입 시 이미 RestoreReady인 상태는 중복 집계하지 않는다
                if (previous is BackupProgress.Running) {
                    analyticsLogger.log(GardenEvent.BackupImport)
                }
            }

            else -> Unit
        }
    }

    override fun handleEvents(viewEvent: ViewEvent) {
        val event = viewEvent as? BackupEvent ?: return
        when (event) {
            BackupEvent.BackClick -> setEffect(BackupEffect.NavigateBack)

            BackupEvent.ExportClick -> setEffect(BackupEffect.LaunchExportPicker(createFileName()))

            BackupEvent.ImportClick -> setState { copy(isImportConfirmVisible = true) }

            BackupEvent.ImportDismiss -> setState { copy(isImportConfirmVisible = false) }

            BackupEvent.ImportConfirm -> {
                setState { copy(isImportConfirmVisible = false) }
                setEffect(BackupEffect.LaunchImportPicker)
            }

            is BackupEvent.ExportUriSelected -> exportBackupUseCase(event.uri)

            is BackupEvent.ImportUriSelected -> prepareRestoreUseCase(event.uri)

            BackupEvent.ResultConfirm -> clearBackupResultUseCase()
        }
    }

    private fun createFileName(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "gardenlog_backup_$timestamp.zip"
    }
}
