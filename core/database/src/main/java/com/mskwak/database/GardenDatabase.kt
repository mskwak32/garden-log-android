package com.mskwak.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mskwak.database.dao.DiaryDao
import com.mskwak.database.dao.PictureDao
import com.mskwak.database.dao.PlantDao
import com.mskwak.database.dao.PlantTaskDao
import com.mskwak.database.dao.WateringLogDao
import com.mskwak.database.entity.*
import com.mskwak.database.migration.*

// @Database 버전과 DatabaseFileSource.currentVersion이 함께 쓰는 단일 값
internal const val DATABASE_VERSION = 10

@Database(
    entities = [PlantEntity::class, DiaryEntity::class, PictureEntity::class, DiaryPictureCrossRef::class, WateringLogEntity::class, PlantTaskEntity::class, PlantTaskLogEntity::class],
    version = DATABASE_VERSION,
    exportSchema = true
)
@TypeConverters(GardenDatabaseConverter::class)
abstract class GardenDatabase : RoomDatabase() {
    abstract fun plantDao(): PlantDao
    abstract fun diaryDao(): DiaryDao
    abstract fun pictureDao(): PictureDao
    abstract fun wateringLogDao(): WateringLogDao
    abstract fun plantTaskDao(): PlantTaskDao

    companion object {
        const val DATABASE_NAME = "garden.db"

        // name은 파일명 또는 절대경로(절대경로면 해당 파일을 연다)
        fun build(context: Context, name: String): GardenDatabase {
            return Room
                .databaseBuilder(context, GardenDatabase::class.java, name)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10
                )
                .build()
        }
    }
}
