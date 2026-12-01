package com.mskwak.data.backup

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.mskwak.database.GardenDatabase
import java.io.File
import timber.log.Timber

/**
 * Application.onCreate()에서 super.onCreate() 전(DB를 열기 전)에 동기로 호출한다.
 * 준비 단계가 만든 스테이징을 기존 데이터 자리로 옮긴다. Room은 쓰지 않는다.
 */
class PendingRestoreApplier internal constructor(
    private val context: Context,
    private val filesDir: File,
    private val noBackupDir: File,
    private val databaseFile: File
) {
    constructor(context: Context) : this(
        context,
        context.filesDir,
        context.noBackupFilesDir,
        context.getDatabasePath(GardenDatabase.DATABASE_NAME)
    )

    private val staging get() = File(noBackupDir, BackupFiles.RESTORE_STAGING)
    private val marker get() = File(noBackupDir, BackupFiles.RESTORE_PENDING)

    /** 마커가 없으면 false. 있으면 적용하고 true. 어느 단계에서 죽어도 재실행하면 끝까지 맞게 끝난다. */
    fun applyIfPending(): Boolean {
        if (!marker.exists()) return false
        try {
            applyPictures()
            applyDatabase()
            // 옛 ID로 된 알림 버튼이 다른 식물에 작동하지 않게 한다.
            NotificationManagerCompat.from(context).cancelAll()
            File(noBackupDir, BackupFiles.ALARM_SYNCED).delete()
            // 마커는 모든 단계가 끝난 뒤 마지막에 지운다. 중간에 죽으면 다음 시작에 재시도된다.
            staging.deleteRecursively()
            marker.delete()
        } catch (e: Exception) {
            // 앱 시작은 막지 않는다. 마커가 남아 있어 다음 시작 때 다시 시도된다.
            Timber.e(e, "apply pending restore failed")
        }
        return true
    }

    /** 마커 없이 남은 스테이징(준비 단계 도중 앱이 죽은 경우)을 지운다. */
    fun cleanUpStaleStaging() {
        try {
            if (!marker.exists() && staging.exists()) staging.deleteRecursively()
        } catch (e: Exception) {
            Timber.e(e, "clean up stale staging failed")
        }
    }

    private fun applyPictures() {
        val src = File(staging, BackupFiles.PICTURE_DIR)
        // 스테이징에 없으면 이전 실행에서 이미 옮긴 것이다.
        if (!src.exists()) return
        val dest = File(filesDir, BackupFiles.PICTURE_DIR)
        // 디렉터리 단위로 교체해 사진이 섞인 중간 상태를 만들지 않는다.
        dest.deleteRecursively()
        filesDir.mkdirs()
        moveOrCopy(src, dest)
    }

    private fun applyDatabase() {
        val src = File(staging, GardenDatabase.DATABASE_NAME)
        // 스테이징에 없으면 이미 옮긴 것이다.
        if (!src.exists()) return
        // 남은 WAL/SHM이 새 DB와 섞이지 않게 먼저 지운다.
        listOf("", "-wal", "-shm", "-journal").forEach {
            File(databaseFile.path + it).delete()
        }
        databaseFile.parentFile?.mkdirs()
        moveOrCopy(src, databaseFile)
    }

    private fun moveOrCopy(src: File, dest: File) {
        if (src.renameTo(dest)) return
        // rename 실패(다른 파일시스템 등) 시 복사 후 삭제로 대체한다.
        dest.deleteRecursively()
        src.copyRecursively(dest, overwrite = true)
        src.deleteRecursively()
    }
}
