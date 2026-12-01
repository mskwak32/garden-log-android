package com.mskwak.database.di

import android.app.Application
import com.mskwak.database.DatabaseFileSource
import com.mskwak.database.GardenDatabase
import com.mskwak.database.source_impl.DatabaseFileSourceImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class DatabaseModule {
    @Provides
    @Singleton
    fun provideGardenDatabase(application: Application): GardenDatabase {
        return GardenDatabase.build(application, GardenDatabase.DATABASE_NAME)
    }

    @Provides
    @Singleton
    fun providePlantDao(gardenDatabase: GardenDatabase) = gardenDatabase.plantDao()

    @Provides
    @Singleton
    fun provideDiaryDao(gardenDatabase: GardenDatabase) = gardenDatabase.diaryDao()

    @Provides
    @Singleton
    fun providePictureDao(gardenDatabase: GardenDatabase) = gardenDatabase.pictureDao()

    @Provides
    @Singleton
    fun provideWateringLogDao(gardenDatabase: GardenDatabase) = gardenDatabase.wateringLogDao()

    @Provides
    @Singleton
    fun providePlantTaskDao(gardenDatabase: GardenDatabase) = gardenDatabase.plantTaskDao()

    @Provides
    @Singleton
    fun provideDatabaseFileSource(application: Application, gardenDatabase: GardenDatabase): DatabaseFileSource =
        DatabaseFileSourceImpl(application, gardenDatabase)
}
