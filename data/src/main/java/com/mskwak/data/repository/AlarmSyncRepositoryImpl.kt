package com.mskwak.data.repository

import android.app.Application
import com.mskwak.data.backup.BackupFiles
import com.mskwak.domain.repository.AlarmSyncRepository
import java.io.File
import javax.inject.Inject

// noBackupFilesDir는 D2D와 클라우드 백업에서 OS가 항상 제외하므로,
// 복원된 기기에서 알람 등록 표식이 따라오지 않고 알람이 다시 등록된다.
internal class AlarmSyncRepositoryImpl @Inject constructor(
    application: Application
) : AlarmSyncRepository {
    private val dir: File = application.noBackupFilesDir

    override fun isAlarmSynced(): Boolean = File(dir, BackupFiles.ALARM_SYNCED).exists()

    override fun markAlarmSynced() = mark(BackupFiles.ALARM_SYNCED)

    override fun clearAlarmSynced() {
        File(dir, BackupFiles.ALARM_SYNCED).delete()
    }

    override fun isExactAlarmPrompted(): Boolean = File(dir, BackupFiles.EXACT_ALARM_PROMPTED).exists()

    override fun markExactAlarmPrompted() = mark(BackupFiles.EXACT_ALARM_PROMPTED)

    private fun mark(name: String) {
        dir.mkdirs()
        File(dir, name).createNewFile()
    }
}
