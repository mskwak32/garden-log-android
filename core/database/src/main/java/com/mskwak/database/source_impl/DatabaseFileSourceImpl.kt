package com.mskwak.database.source_impl

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import com.mskwak.database.DATABASE_VERSION
import com.mskwak.database.DatabaseFileSource
import com.mskwak.database.GardenDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

internal class DatabaseFileSourceImpl @Inject constructor(
    private val application: Application,
    private val gardenDatabase: GardenDatabase
) : DatabaseFileSource {

    override val currentVersion: Int = DATABASE_VERSION

    override fun databaseFile(): File = application.getDatabasePath(GardenDatabase.DATABASE_NAME)

    override suspend fun checkpoint() {
        withContext(Dispatchers.IO) {
            gardenDatabase.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(TRUNCATE)")
                .use { it.moveToFirst() }
        }
    }

    // 마이그레이션 전 파일일 수 있어 Room 대신 SQLite로 헤더만 읽는다
    override fun readUserVersion(file: File): Int? {
        return try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
        } catch (e: Exception) {
            null
        }
    }

    override fun openAt(file: File): GardenDatabase = GardenDatabase.build(application, file.absolutePath)

    override suspend fun integrityCheck(db: GardenDatabase): Boolean = withContext(Dispatchers.IO) {
        db.openHelper.writableDatabase.query("PRAGMA integrity_check").use {
            it.moveToFirst() && it.getString(0) == "ok"
        }
    }
}
