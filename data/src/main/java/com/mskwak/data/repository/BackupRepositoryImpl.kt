package com.mskwak.data.repository

import android.app.Application
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import com.mskwak.data.backup.BackupFiles
import com.mskwak.database.DatabaseFileSource
import com.mskwak.domain.model.BackupError
import com.mskwak.domain.model.BackupProgress
import com.mskwak.domain.model.BackupTaskKind
import com.mskwak.domain.repository.AlarmSyncRepository
import com.mskwak.domain.repository.BackupRepository
import com.mskwak.file.ArchiveEntry
import com.mskwak.file.ArchiveSource
import com.mskwak.file.BackupArchiveDataSource
import com.mskwak.file.BackupArchiveNames
import com.mskwak.file.InvalidArchiveException
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber

@Singleton
internal class BackupRepositoryImpl @Inject constructor(
    private val application: Application,
    private val databaseFileSource: DatabaseFileSource,
    private val archive: BackupArchiveDataSource,
    private val alarmSyncRepository: AlarmSyncRepository
) : BackupRepository {
    // 화면이 사라져도 작업이 계속되도록 앱 범위 스코프에서 실행한다.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _progress = MutableStateFlow<BackupProgress>(BackupProgress.Idle)
    override val progress: StateFlow<BackupProgress> = _progress.asStateFlow()

    private val noBackupDir get() = application.noBackupFilesDir
    private val stagingDir get() = File(noBackupDir, BackupFiles.RESTORE_STAGING)
    private val markerFile get() = File(noBackupDir, BackupFiles.RESTORE_PENDING)

    /** 이미 Running이면 false. 확인과 전환을 원자적으로 한다. */
    private fun tryStart(kind: BackupTaskKind): Boolean {
        val next = BackupProgress.Running(kind, 0, null)
        while (true) {
            val cur = _progress.value
            if (cur is BackupProgress.Running) return false
            if (_progress.compareAndSet(cur, next)) return true
        }
    }

    override fun startExport(uri: String) {
        if (!tryStart(BackupTaskKind.EXPORT)) return
        scope.launch {
            try {
                export(uri)
                _progress.value = BackupProgress.ExportDone
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "export failed")
                _progress.value = BackupProgress.Failed(BackupTaskKind.EXPORT, BackupError.UNKNOWN)
            }
        }
    }

    private suspend fun export(uri: String) {
        databaseFileSource.checkpoint()
        val entries = mutableListOf<ArchiveEntry>()
        entries += ArchiveEntry(
            BackupArchiveNames.DATABASE,
            ArchiveSource.FromFile(databaseFileSource.databaseFile()),
            compress = true
        )
        val pictures = File(application.filesDir, BackupFiles.PICTURE_DIR)
            .listFiles()?.filter { it.isFile }.orEmpty()
        pictures.forEach {
            entries += ArchiveEntry(
                "${BackupArchiveNames.PICTURE_DIR}/${it.name}",
                ArchiveSource.FromFile(it),
                compress = false
            )
        }
        val manifest = JSONObject().apply {
            put("formatVersion", BackupFiles.FORMAT_VERSION)
            put("dbVersion", databaseFileSource.currentVersion)
            put(
                "appVersionCode",
                PackageInfoCompat.getLongVersionCode(
                    application.packageManager.getPackageInfo(application.packageName, 0)
                )
            )
            put("createdAt", System.currentTimeMillis())
            put("pictureCount", pictures.size)
        }
        // manifest는 반드시 마지막. 중간에 끊긴 파일은 manifest가 없어 복원 시 걸러진다.
        entries += ArchiveEntry(
            BackupArchiveNames.MANIFEST,
            ArchiveSource.FromBytes(manifest.toString().toByteArray(Charsets.UTF_8)),
            compress = true
        )
        archive.write(Uri.parse(uri), entries) { done, total ->
            _progress.value = BackupProgress.Running(BackupTaskKind.EXPORT, done.toLong(), total.toLong())
        }
    }

    private class RestoreFailure(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)

    override fun startPrepareRestore(uri: String, beforeCommit: suspend () -> Unit) {
        if (!tryStart(BackupTaskKind.IMPORT)) return
        scope.launch {
            try {
                prepareRestore(Uri.parse(uri), beforeCommit)
                _progress.value = BackupProgress.RestoreReady
            } catch (e: CancellationException) {
                stagingDir.deleteRecursively()
                throw e
            } catch (e: Exception) {
                val error = (e as? RestoreFailure)?.error ?: BackupError.UNKNOWN
                if (error == BackupError.UNKNOWN) Timber.e(e, "prepare restore failed")
                // 실패하면 스테이징을 지운다. 기존 데이터는 건드리지 않았다.
                stagingDir.deleteRecursively()
                _progress.value = BackupProgress.Failed(BackupTaskKind.IMPORT, error)
            }
        }
    }

    private suspend fun prepareRestore(uri: Uri, beforeCommit: suspend () -> Unit) {
        val staging = stagingDir
        markerFile.delete()
        staging.deleteRecursively()
        staging.mkdirs()

        val size = archive.size(uri)
        // 압축을 풀면 커지고 기존 데이터와 잠시 함께 있으므로 여유를 둔다.
        if (size != null && noBackupDir.usableSpace < size * 2 + SPACE_MARGIN) {
            throw RestoreFailure(BackupError.NOT_ENOUGH_SPACE)
        }

        val extracted = try {
            archive.extract(uri, staging) { read, total ->
                _progress.value = BackupProgress.Running(BackupTaskKind.IMPORT, read, total)
            }
        } catch (e: InvalidArchiveException) {
            throw RestoreFailure(BackupError.CORRUPTED, e)
        } catch (e: IOException) {
            val noSpace = e.message?.contains("ENOSPC") == true
            throw RestoreFailure(if (noSpace) BackupError.NOT_ENOUGH_SPACE else BackupError.UNKNOWN, e)
        }

        // 둘 중 하나라도 없으면 중간에 잘린 파일이다.
        if (BackupArchiveNames.MANIFEST !in extracted || BackupArchiveNames.DATABASE !in extracted) {
            throw RestoreFailure(BackupError.CORRUPTED)
        }

        val current = databaseFileSource.currentVersion
        val dbVersion = try {
            val json = JSONObject(File(staging, BackupArchiveNames.MANIFEST).readText(Charsets.UTF_8))
            if (json.getInt("formatVersion") != BackupFiles.FORMAT_VERSION) {
                throw RestoreFailure(BackupError.CORRUPTED)
            }
            json.getInt("dbVersion")
        } catch (e: RestoreFailure) {
            throw e
        } catch (e: Exception) {
            throw RestoreFailure(BackupError.CORRUPTED, e)
        }
        if (dbVersion > current) throw RestoreFailure(BackupError.NEWER_VERSION)

        val stagingDb = File(staging, BackupArchiveNames.DATABASE)
        val userVersion = databaseFileSource.readUserVersion(stagingDb)
            ?: throw RestoreFailure(BackupError.CORRUPTED)
        if (userVersion > current) throw RestoreFailure(BackupError.NEWER_VERSION)

        // 사진이 0장이어도 적용 단계에서 디렉터리를 통째로 교체할 수 있게 항상 만든다.
        val stagingPictures = File(staging, BackupFiles.PICTURE_DIR)
        stagingPictures.mkdirs()

        verifyAndFixPaths(stagingDb, stagingPictures)

        listOf("-wal", "-shm", "-journal").forEach { File(staging, "${BackupArchiveNames.DATABASE}$it").delete() }

        // 커밋 순서가 중요하다.
        // 1) 알람 등록 표식을 먼저 지운다. 알람 취소 직후 앱이 죽어도 다음 시작 때 기존 데이터 기준으로 재등록된다.
        alarmSyncRepository.clearAlarmSynced()
        // 2) 기존 알람 전부 취소
        beforeCommit()
        // 3) 마커는 마지막에 쓴다. 이 시점부터 다음 시작에 적용된다.
        markerFile.parentFile?.mkdirs()
        markerFile.createNewFile()
    }

    /** 스테이징 DB를 열어 무결성 검사와 사진 경로 보정을 한다. 실패는 모두 CORRUPTED. */
    private suspend fun verifyAndFixPaths(stagingDb: File, stagingPictures: File) {
        val targetDir = File(application.filesDir, BackupFiles.PICTURE_DIR)
        try {
            val db = databaseFileSource.openAt(stagingDb)
            try {
                if (!databaseFileSource.integrityCheck(db)) throw RestoreFailure(BackupError.CORRUPTED)
                val dao = db.pictureDao()
                dao.getAllPictures().forEach { pic ->
                    val name = listOf(File(pic.path).name, pic.fileName)
                        .firstOrNull { File(stagingPictures, it).exists() } ?: return@forEach
                    val newPath = File(targetDir, name).absolutePath
                    if (newPath != pic.path) dao.updatePath(pic.id, newPath)
                }
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
            } finally {
                db.close()
            }
        } catch (e: RestoreFailure) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 마이그레이션이나 SQLite 예외
            throw RestoreFailure(BackupError.CORRUPTED, e)
        }
    }

    override fun clearResult() {
        val cur = _progress.value
        if (cur is BackupProgress.ExportDone || cur is BackupProgress.Failed) {
            _progress.compareAndSet(cur, BackupProgress.Idle)
        }
    }

    private companion object {
        const val SPACE_MARGIN = 20L * 1024 * 1024
    }
}
