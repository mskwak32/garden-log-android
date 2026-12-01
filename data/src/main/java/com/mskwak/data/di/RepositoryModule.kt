package com.mskwak.data.di

import com.mskwak.data.repository.*
import com.mskwak.domain.repository.*
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindPlantRepository(impl: PlantRepositoryImpl): PlantRepository

    @Binds
    @Singleton
    abstract fun bindAppConfigRepository(impl: AppConfigRepositoryImpl): AppConfigRepository

    @Binds
    @Singleton
    abstract fun bindDiaryRepository(impl: DiaryRepositoryImpl): DiaryRepository

    @Binds
    @Singleton
    abstract fun bindPictureRepository(impl: PictureRepositoryImpl): PictureRepository

    @Binds
    @Singleton
    abstract fun bindWateringLogRepository(impl: WateringLogRepositoryImpl): WateringLogRepository

    @Binds
    @Singleton
    abstract fun bindPlantTaskRepository(impl: PlantTaskRepositoryImpl): PlantTaskRepository

    @Binds
    @Singleton
    abstract fun bindExportRepository(impl: ExportRepositoryImpl): ExportRepository

    @Binds
    @Singleton
    abstract fun bindUserPreferenceRepository(impl: UserPreferenceRepositoryImpl): UserPreferenceRepository

    @Binds
    @Singleton
    abstract fun bindAlarmSyncRepository(impl: AlarmSyncRepositoryImpl): AlarmSyncRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository
}
