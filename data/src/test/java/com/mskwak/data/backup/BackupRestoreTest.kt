package com.mskwak.data.backup

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.mskwak.data.repository.BackupRepositoryImpl
import com.mskwak.database.DatabaseFileSource
import com.mskwak.database.GardenDatabase
import com.mskwak.database.entity.AlarmEntity
import com.mskwak.database.entity.DiaryEntity
import com.mskwak.database.entity.DiaryPictureCrossRef
import com.mskwak.database.entity.PictureEntity
import com.mskwak.database.entity.PlantEntity
import com.mskwak.domain.model.BackupError
import com.mskwak.domain.model.BackupProgress
import com.mskwak.domain.model.BackupTaskKind
import com.mskwak.domain.repository.AlarmSyncRepository
import com.mskwak.file.ArchiveEntry
import com.mskwak.file.ArchiveSource
import com.mskwak.file.BackupArchiveDataSource
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BackupRestoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var app: Application
    private lateinit var live: GardenDatabase
    private lateinit var fileSource: TestDatabaseFileSource
    private lateinit var alarmSync: FakeAlarmSyncRepository
    private lateinit var repository: BackupRepositoryImpl
    private lateinit var pictureDir: File
    private lateinit var staging: File
    private lateinit var marker: File

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        live = GardenDatabase.build(app, GardenDatabase.DATABASE_NAME)
        fileSource = TestDatabaseFileSource(app) { live }
        alarmSync = FakeAlarmSyncRepository()
        repository = BackupRepositoryImpl(app, fileSource, TestArchive(), alarmSync)
        pictureDir = File(app.filesDir, BackupFiles.PICTURE_DIR).apply { mkdirs() }
        staging = File(app.noBackupFilesDir, BackupFiles.RESTORE_STAGING)
        marker = File(app.noBackupFilesDir, BackupFiles.RESTORE_PENDING)
    }

    @After
    fun tearDown() {
        closeLive()
    }

    @Test
    fun exportThenRestoreBringsBackPlantPictureAndDiary() = runBlocking {
        seedPlantWithPictureAndDiary()
        val backup = File(tempFolder.root, "backup.zip")

        repository.startExport(backup.toURI().toString())
        assertEquals(BackupProgress.ExportDone, awaitResult())

        // 원본을 지운다.
        val plant = live.plantDao().getAllPlants().single()
        live.plantDao().deletePlant(plant)
        File(pictureDir, "x.jpg").delete()
        assertTrue(live.plantDao().getAllPlants().isEmpty())

        repository.clearResult()
        var beforeCommitCalled = false
        repository.startPrepareRestore(backup.toURI().toString()) { beforeCommitCalled = true }
        assertEquals(BackupProgress.RestoreReady, awaitResult())
        assertTrue(marker.exists())
        assertTrue(beforeCommitCalled)
        assertTrue(alarmSync.cleared)

        // 앱 재시작 시점을 흉내 낸다: DB를 닫고 적용한 뒤 다시 연다.
        closeLive()
        File(app.noBackupFilesDir, BackupFiles.ALARM_SYNCED).writeText("1")
        assertTrue(applier().applyIfPending())

        live = GardenDatabase.build(app, GardenDatabase.DATABASE_NAME)
        val restoredPlant = live.plantDao().getAllPlants().single()
        assertEquals("식물", restoredPlant.name)
        val pictures = live.pictureDao().getAllPictures()
        assertEquals(listOf(File(pictureDir, "x.jpg").absolutePath), pictures.map { it.path })
        assertEquals("jpg-bytes", File(pictureDir, "x.jpg").readText())
        val diaryId = live.diaryDao().getDiaryIdsByPlantId(restoredPlant.id).single()
        assertEquals(listOf(pictures.single().id), live.pictureDao().getDiaryPictureIds(diaryId))
        assertFalse(marker.exists())
        assertFalse(staging.exists())
        assertFalse(File(app.noBackupFilesDir, BackupFiles.ALARM_SYNCED).exists())
    }

    @Test
    fun prepareFailsWithCorruptedWhenManifestMissingAndKeepsExistingData() = runBlocking {
        seedPlantWithPictureAndDiary()
        val broken = zipFile("broken.zip", DB_NAME to "db-bytes")

        assertPrepareFails(broken, BackupError.CORRUPTED)
    }

    @Test
    fun prepareFailsWithNewerVersionWhenManifestDbVersionIsHigherAndKeepsExistingData() = runBlocking {
        seedPlantWithPictureAndDiary()
        val newer = zipFile("newer.zip", DB_NAME to "db-bytes", MANIFEST_NAME to manifest(dbVersion = 11))

        assertPrepareFails(newer, BackupError.NEWER_VERSION)
    }

    @Test
    fun prepareFailsWithCorruptedWhenFileIsNotZipAndKeepsExistingData() = runBlocking {
        seedPlantWithPictureAndDiary()
        val garbage = File(tempFolder.root, "garbage.zip").apply { writeBytes(ByteArray(2048) { (it * 31).toByte() }) }

        assertPrepareFails(garbage, BackupError.CORRUPTED)
    }

    @Test
    fun restoreRewritesPicturePathsToCurrentFilesDir() = runBlocking {
        val sourceDb = File(tempFolder.newFolder("src"), "garden.db")
        val source = GardenDatabase.build(app, sourceDb.absolutePath)
        source.pictureDao().insertPicture(
            PictureEntity(path = "/data/user/10/다른패키지/files/plantPicture/y.jpg", fileName = "y.jpg", createdAt = 1)
        )
        source.pictureDao().insertPicture(
            PictureEntity(path = "file:///old/plantPicture/z.jpg", fileName = "unknown", createdAt = 2)
        )
        source.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        source.close()
        val backup = File(tempFolder.root, "paths.zip")
        ZipOutputStream(backup.outputStream()).use { zip ->
            zip.put(DB_NAME, sourceDb.readBytes())
            zip.put(MANIFEST_NAME, manifest(dbVersion = 10).toByteArray())
            zip.put("plantPicture/y.jpg", "y".toByteArray())
            zip.put("plantPicture/z.jpg", "z".toByteArray())
        }

        repository.startPrepareRestore(backup.toURI().toString()) { }
        assertEquals(BackupProgress.RestoreReady, awaitResult())
        closeLive()
        applier().applyIfPending()

        live = GardenDatabase.build(app, GardenDatabase.DATABASE_NAME)
        assertEquals(
            setOf(File(pictureDir, "y.jpg").absolutePath, File(pictureDir, "z.jpg").absolutePath),
            live.pictureDao().getAllPictures().map { it.path }.toSet()
        )
        assertTrue(File(pictureDir, "y.jpg").exists())
        assertTrue(File(pictureDir, "z.jpg").exists())
    }

    @Test
    fun applyWithoutStagedPicturesReplacesDatabaseAndKeepsMovedPictures() {
        // 이전 실행에서 사진은 이미 옮겨진 상태
        val kept = File(pictureDir, "kept.jpg").apply { writeText("kept") }
        val dbFile = app.getDatabasePath(GardenDatabase.DATABASE_NAME)
        closeLive()
        dbFile.parentFile!!.mkdirs()
        dbFile.writeText("old-db")
        File(dbFile.path + "-wal").writeText("old-wal")
        staging.mkdirs()
        File(staging, GardenDatabase.DATABASE_NAME).writeText("new-db")
        marker.createNewFile()

        assertTrue(applier().applyIfPending())

        assertEquals("new-db", dbFile.readText())
        assertFalse(File(dbFile.path + "-wal").exists())
        assertTrue(kept.exists())
        assertEquals("kept", kept.readText())
        assertFalse(marker.exists())
        assertFalse(staging.exists())
    }

    @Test
    fun cleanUpStaleStagingRemovesStagingOnlyWithoutMarker() {
        staging.mkdirs()
        File(staging, "garden.db").writeText("x")
        marker.createNewFile()

        applier().cleanUpStaleStaging()
        assertTrue(staging.exists())

        marker.delete()
        applier().cleanUpStaleStaging()
        assertFalse(staging.exists())
    }

    private suspend fun assertPrepareFails(backup: File, error: BackupError) {
        var beforeCommitCalled = false
        repository.startPrepareRestore(backup.toURI().toString()) { beforeCommitCalled = true }

        assertEquals(BackupProgress.Failed(BackupTaskKind.IMPORT, error), awaitResult())
        assertFalse(beforeCommitCalled)
        assertFalse(marker.exists())
        assertFalse(staging.exists())
        // 기존 데이터는 그대로
        assertEquals(listOf("식물"), live.plantDao().getAllPlants().map { it.name })
        assertEquals(1, live.pictureDao().getAllPictures().size)
        assertEquals("jpg-bytes", File(pictureDir, "x.jpg").readText())
    }

    private suspend fun seedPlantWithPictureAndDiary() {
        val photo = File(pictureDir, "x.jpg").apply { writeText("jpg-bytes") }
        val pictureId = live.pictureDao()
            .insertPicture(PictureEntity(path = photo.absolutePath, fileName = "x.jpg", createdAt = 1)).toInt()
        val plantId = live.plantDao().insertPlant(
            PlantEntity(
                name = "식물", createdDate = LocalDate.of(2026, 1, 1), waterPeriod = 3,
                lastWateringDate = LocalDate.of(2026, 1, 1),
                wateringAlarm = AlarmEntity(LocalTime.NOON, false), pictureId = pictureId, memo = null
            )
        ).toInt()
        val diaryId = live.diaryDao().insertDiary(
            DiaryEntity(plantId = plantId, memo = "일기", createdDate = LocalDate.of(2026, 1, 2))
        ).toInt()
        live.pictureDao().insertDiaryPictureCrossRef(DiaryPictureCrossRef(diaryId, pictureId))
    }

    private suspend fun awaitResult(): BackupProgress = withTimeout(20_000) {
        repository.progress.first {
            it is BackupProgress.ExportDone || it is BackupProgress.RestoreReady || it is BackupProgress.Failed
        }
    }

    private fun closeLive() {
        live.close()
    }

    private fun applier() = PendingRestoreApplier(
        app, app.filesDir, app.noBackupFilesDir, app.getDatabasePath(GardenDatabase.DATABASE_NAME)
    )

    private fun manifest(dbVersion: Int) =
        """{"formatVersion":${BackupFiles.FORMAT_VERSION},"dbVersion":$dbVersion,"appVersionCode":1,"createdAt":0,"pictureCount":0}"""

    private fun zipFile(name: String, vararg entries: Pair<String, String>): File =
        File(tempFolder.root, name).also { file ->
            ZipOutputStream(file.outputStream()).use { zip -> entries.forEach { zip.put(it.first, it.second.toByteArray()) } }
        }

    private fun ZipOutputStream.put(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private class FakeAlarmSyncRepository : AlarmSyncRepository {
        var cleared = false
        override fun isAlarmSynced() = !cleared
        override fun markAlarmSynced() { cleared = false }
        override fun clearAlarmSynced() { cleared = true }
        override fun isExactAlarmPrompted() = false
        override fun markExactAlarmPrompted() {}
    }

    // 실제 구현(DatabaseFileSourceImpl)은 core/database의 internal이라 같은 동작으로 다시 만든다.
    private class TestDatabaseFileSource(
        private val app: Application,
        private val liveDb: () -> GardenDatabase
    ) : DatabaseFileSource {
        override val currentVersion: Int = 10
        override fun databaseFile(): File = app.getDatabasePath(GardenDatabase.DATABASE_NAME)
        override suspend fun checkpoint() {
            liveDb().openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }
        override fun readUserVersion(file: File): Int? = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
        } catch (e: Exception) {
            null
        }
        override fun openAt(file: File): GardenDatabase = GardenDatabase.build(app, file.absolutePath)
        override suspend fun integrityCheck(db: GardenDatabase): Boolean =
            db.openHelper.writableDatabase.query("PRAGMA integrity_check").use {
                it.moveToFirst() && it.getString(0) == "ok"
            }
    }

    // file:// Uri의 경로를 java.util.zip으로 읽고 쓴다. 허용 이름 검사는 core/file 테스트가 맡는다.
    private class TestArchive : BackupArchiveDataSource {
        // Windows에서 file:///C:/... 의 path는 "/C:/..."라 앞 슬래시를 떼어야 한다.
        private fun uriFile(uri: Uri) = File(uri.path!!.replace(Regex("^/([A-Za-z]:)"), "$1"))

        override suspend fun write(uri: Uri, entries: List<ArchiveEntry>, onProgress: (Int, Int) -> Unit) {
            ZipOutputStream(uriFile(uri).outputStream()).use { zip ->
                entries.forEachIndexed { index, entry ->
                    zip.putNextEntry(ZipEntry(entry.name))
                    when (val source = entry.source) {
                        is ArchiveSource.FromBytes -> zip.write(source.bytes)
                        is ArchiveSource.FromFile -> zip.write(source.file.readBytes())
                    }
                    zip.closeEntry()
                    onProgress(index + 1, entries.size)
                }
            }
        }

        override suspend fun extract(
            uri: Uri, targetDir: File, onProgress: (Long, Long?) -> Unit
        ): List<String> {
            val names = mutableListOf<String>()
            ZipInputStream(uriFile(uri).inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val dest = File(targetDir, entry.name)
                    dest.parentFile?.mkdirs()
                    dest.outputStream().use { zip.copyTo(it) }
                    names += entry.name
                }
            }
            return names
        }

        override fun size(uri: Uri): Long? = uriFile(uri).length()
    }

    private companion object {
        const val DB_NAME = "garden.db"
        const val MANIFEST_NAME = "manifest.json"
    }
}
