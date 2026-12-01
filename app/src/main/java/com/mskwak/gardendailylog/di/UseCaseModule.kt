package com.mskwak.gardendailylog.di

import com.mskwak.domain.repository.*
import com.mskwak.domain.usecase.alarm.CancelAllAlarmsUseCase
import com.mskwak.domain.usecase.alarm.HasActiveAlarmsUseCase
import com.mskwak.domain.usecase.alarm.ResetAllAlarmsUseCase
import com.mskwak.domain.usecase.backup.ClearBackupResultUseCase
import com.mskwak.domain.usecase.backup.ExportBackupUseCase
import com.mskwak.domain.usecase.backup.GetBackupProgressUseCase
import com.mskwak.domain.usecase.backup.PrepareRestoreUseCase
import com.mskwak.domain.usecase.config.GetMinimumAppVersionUseCase
import com.mskwak.domain.usecase.config.IsFeedbackVisibleUseCase
import com.mskwak.domain.usecase.diary.*
import com.mskwak.domain.usecase.export.DeleteExportedFileUseCase
import com.mskwak.domain.usecase.export.GenerateExportUseCase
import com.mskwak.domain.usecase.export.GetDiaryExportDaysUseCase
import com.mskwak.domain.usecase.export.GetExportDateRangeUseCase
import com.mskwak.domain.usecase.export.GetExportedFilesUseCase
import com.mskwak.domain.usecase.picture.DeletePictureUseCase
import com.mskwak.domain.usecase.picture.DeleteUnusedPicturesUseCase
import com.mskwak.domain.usecase.picture.SavePictureUseCase
import com.mskwak.domain.usecase.plant.*
import com.mskwak.domain.usecase.preference.*
import com.mskwak.domain.usecase.task.*
import com.mskwak.domain.usecase.watering.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
class UseCaseModule {

    /* Alarm UseCases */
    @Provides
    fun provideResetAllAlarmsUseCase(
        plantRepository: PlantRepository,
        plantTaskRepository: PlantTaskRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = ResetAllAlarmsUseCase(
        plantRepository,
        plantTaskRepository,
        setWateringAlarmUseCase,
        setPlantTaskAlarmUseCase
    )

    @Provides
    fun provideCancelAllAlarmsUseCase(
        plantRepository: PlantRepository,
        plantTaskRepository: PlantTaskRepository,
        wateringAlarmRepository: WateringAlarmRepository,
        plantTaskAlarmRepository: PlantTaskAlarmRepository
    ) = CancelAllAlarmsUseCase(
        plantRepository,
        plantTaskRepository,
        wateringAlarmRepository,
        plantTaskAlarmRepository
    )

    @Provides
    fun provideHasActiveAlarmsUseCase(
        plantRepository: PlantRepository,
        plantTaskRepository: PlantTaskRepository
    ) = HasActiveAlarmsUseCase(plantRepository, plantTaskRepository)

    /* Backup UseCases */
    @Provides
    fun provideExportBackupUseCase(backupRepository: BackupRepository) =
        ExportBackupUseCase(backupRepository)

    @Provides
    fun providePrepareRestoreUseCase(
        backupRepository: BackupRepository,
        cancelAllAlarmsUseCase: CancelAllAlarmsUseCase
    ) = PrepareRestoreUseCase(backupRepository, cancelAllAlarmsUseCase)

    @Provides
    fun provideGetBackupProgressUseCase(backupRepository: BackupRepository) =
        GetBackupProgressUseCase(backupRepository)

    @Provides
    fun provideClearBackupResultUseCase(backupRepository: BackupRepository) =
        ClearBackupResultUseCase(backupRepository)

    /* Watering UseCases */
    @Provides
    fun provideGetRemainWateringDateUseCase(): GetRemainWateringDateUseCase {
        return GetRemainWateringDateUseCase()
    }

    @Provides
    fun provideSetWateringAlarmUseCase(
        plantRepository: PlantRepository,
        wateringAlarmRepository: WateringAlarmRepository
    ): SetWateringAlarmUseCase {
        return SetWateringAlarmUseCase(
            plantRepository,
            wateringAlarmRepository
        )
    }

    @Provides
    fun provideGetWateringDaysUseCase(
        getRemainWateringDateUseCase: GetRemainWateringDateUseCase
    ): GetWateringDaysUseCase {
        return GetWateringDaysUseCase(getRemainWateringDateUseCase)
    }

    @Provides
    fun provideUpdateWateringAlarmActivationUseCase(
        plantRepository: PlantRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase
    ): UpdateWateringAlarmActivationUseCase {
        return UpdateWateringAlarmActivationUseCase(plantRepository, setWateringAlarmUseCase)
    }

    @Provides
    fun provideAddWateringLogUseCase(
        wateringLogRepository: WateringLogRepository
    ): AddWateringLogUseCase {
        return AddWateringLogUseCase(wateringLogRepository)
    }

    @Provides
    fun provideGetWateringLogExistsUseCase(
        wateringLogRepository: WateringLogRepository
    ): GetWateringLogExistsUseCase {
        return GetWateringLogExistsUseCase(wateringLogRepository)
    }

    @Provides
    fun provideUpdateWateringLogUseCase(
        wateringLogRepository: WateringLogRepository,
        plantRepository: PlantRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase
    ) = UpdateWateringLogUseCase(wateringLogRepository, plantRepository, setWateringAlarmUseCase)

    @Provides
    fun provideGetWateringDatesUseCase(wateringLogRepository: WateringLogRepository) =
        GetWateringDatesUseCase(wateringLogRepository)

    @Provides
    fun provideWateringNowUseCase(updateWateringLogUseCase: UpdateWateringLogUseCase) =
        WateringNowUseCase(updateWateringLogUseCase)

    @Provides
    fun provideCancelTodayWateringUseCase(updateWateringLogUseCase: UpdateWateringLogUseCase) =
        CancelTodayWateringUseCase(updateWateringLogUseCase)

    /* Plant UseCases */
    @Provides
    fun provideGetPlantsWithSortOrderUseCase(
        plantRepository: PlantRepository,
        getRemainWateringDateUseCase: GetRemainWateringDateUseCase
    ): GetPlantsWithSortOrderUseCase {
        return GetPlantsWithSortOrderUseCase(plantRepository, getRemainWateringDateUseCase)
    }

    @Provides
    fun provideAddPlantUseCase(
        plantRepository: PlantRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase
    ): AddPlantUseCase {
        return AddPlantUseCase(plantRepository, setWateringAlarmUseCase)
    }

    @Provides
    fun provideDeletePlantUseCase(
        plantRepository: PlantRepository,
        diaryRepository: DiaryRepository,
        pictureRepository: PictureRepository,
        plantTaskRepository: PlantTaskRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ): DeletePlantUseCase {
        return DeletePlantUseCase(
            plantRepository,
            diaryRepository,
            pictureRepository,
            plantTaskRepository,
            setWateringAlarmUseCase,
            setPlantTaskAlarmUseCase
        )
    }

    @Provides
    fun provideGetPlantUseCase(plantRepository: PlantRepository): GetPlantUseCase {
        return GetPlantUseCase(plantRepository)
    }

    @Provides
    fun provideUpdatePlantUseCase(
        plantRepository: PlantRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase
    ): UpdatePlantUseCase {
        return UpdatePlantUseCase(plantRepository, setWateringAlarmUseCase)
    }

    @Provides
    fun provideGetPlantNameUseCase(plantRepository: PlantRepository): GetPlantNameUseCase {
        return GetPlantNameUseCase(plantRepository)
    }

    @Provides
    fun provideHarvestPlantUseCase(
        plantRepository: PlantRepository,
        plantTaskRepository: PlantTaskRepository,
        setWateringAlarmUseCase: SetWateringAlarmUseCase,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ): HarvestPlantUseCase {
        return HarvestPlantUseCase(
            plantRepository,
            plantTaskRepository,
            setWateringAlarmUseCase,
            setPlantTaskAlarmUseCase
        )
    }

    /* Task UseCases */
    @Provides
    fun provideGetNextDueDateUseCase() = GetNextDueDateUseCase()

    @Provides
    fun provideGetTaskRemainDaysUseCase(getNextDueDateUseCase: GetNextDueDateUseCase) =
        GetTaskRemainDaysUseCase(getNextDueDateUseCase)

    @Provides
    fun provideGetPlantTasksUseCase(plantTaskRepository: PlantTaskRepository) =
        GetPlantTasksUseCase(plantTaskRepository)

    @Provides
    fun provideGetNearestTaskDueDatesUseCase(
        plantTaskRepository: PlantTaskRepository,
        getNextDueDateUseCase: GetNextDueDateUseCase
    ) = GetNearestTaskDueDatesUseCase(plantTaskRepository, getNextDueDateUseCase)

    @Provides
    fun provideSetPlantTaskAlarmUseCase(
        plantTaskRepository: PlantTaskRepository,
        plantRepository: PlantRepository,
        plantTaskAlarmRepository: PlantTaskAlarmRepository,
        getNextDueDateUseCase: GetNextDueDateUseCase
    ) = SetPlantTaskAlarmUseCase(
        plantTaskRepository,
        plantRepository,
        plantTaskAlarmRepository,
        getNextDueDateUseCase
    )

    @Provides
    fun provideAddPlantTaskUseCase(
        plantTaskRepository: PlantTaskRepository,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = AddPlantTaskUseCase(plantTaskRepository, setPlantTaskAlarmUseCase)

    @Provides
    fun provideUpdatePlantTaskUseCase(
        plantTaskRepository: PlantTaskRepository,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = UpdatePlantTaskUseCase(plantTaskRepository, setPlantTaskAlarmUseCase)

    @Provides
    fun provideDeletePlantTaskUseCase(
        plantTaskRepository: PlantTaskRepository,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = DeletePlantTaskUseCase(plantTaskRepository, setPlantTaskAlarmUseCase)

    @Provides
    fun provideUpdatePlantTaskLogUseCase(
        plantTaskRepository: PlantTaskRepository,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = UpdatePlantTaskLogUseCase(plantTaskRepository, setPlantTaskAlarmUseCase)

    @Provides
    fun provideUpdatePlantTaskAlarmActivationUseCase(
        plantTaskRepository: PlantTaskRepository,
        setPlantTaskAlarmUseCase: SetPlantTaskAlarmUseCase
    ) = UpdatePlantTaskAlarmActivationUseCase(plantTaskRepository, setPlantTaskAlarmUseCase)

    @Provides
    fun provideGetTaskLogDatesUseCase(plantTaskRepository: PlantTaskRepository) =
        GetTaskLogDatesUseCase(plantTaskRepository)

    @Provides
    fun provideGetPlantTaskLogsUseCase(plantTaskRepository: PlantTaskRepository) =
        GetPlantTaskLogsUseCase(plantTaskRepository)

    @Provides
    fun provideGetPlantTaskLogsByRangeUseCase(plantTaskRepository: PlantTaskRepository) =
        GetPlantTaskLogsByRangeUseCase(plantTaskRepository)

    /* Config UseCases */
    @Provides
    fun provideGetMinimumAppVersionUseCase(
        appConfigRepository: AppConfigRepository
    ): GetMinimumAppVersionUseCase {
        return GetMinimumAppVersionUseCase(appConfigRepository)
    }

    @Provides
    fun provideIsFeedbackVisibleUseCase(
        appConfigRepository: AppConfigRepository
    ): IsFeedbackVisibleUseCase {
        return IsFeedbackVisibleUseCase(appConfigRepository)
    }

    /* Picture UseCases */
    @Provides
    fun provideSavePictureUseCase(
        pictureRepository: PictureRepository
    ): SavePictureUseCase {
        return SavePictureUseCase(pictureRepository)
    }

    @Provides
    fun provideDeletePictureUseCase(
        pictureRepository: PictureRepository
    ): DeletePictureUseCase {
        return DeletePictureUseCase(pictureRepository)
    }

    @Provides
    fun provideDeleteUnusedPicturesUseCase(
        pictureRepository: PictureRepository
    ): DeleteUnusedPicturesUseCase {
        return DeleteUnusedPicturesUseCase(pictureRepository)
    }

    /* Diary UseCases */
    @Provides
    fun provideAddDiaryUseCase(
        diaryRepository: DiaryRepository
    ): AddDiaryUseCase {
        return AddDiaryUseCase(diaryRepository)
    }

    @Provides
    fun provideDeleteDiaryUseCase(
        diaryRepository: DiaryRepository,
        pictureRepository: PictureRepository
    ): DeleteDiaryUseCase {
        return DeleteDiaryUseCase(diaryRepository, pictureRepository)
    }

    @Provides
    fun provideGetDiariesByPlantIdUseCase(
        diaryRepository: DiaryRepository
    ): GetDiariesByPlantIdUseCase {
        return GetDiariesByPlantIdUseCase(diaryRepository)
    }

    @Provides
    fun provideGetDiaryUseCase(
        diaryRepository: DiaryRepository
    ): GetDiaryUseCase {
        return GetDiaryUseCase(diaryRepository)
    }

    @Provides
    fun provideGetDiariesUseCase(
        diaryRepository: DiaryRepository
    ): GetDiariesUseCase {
        return GetDiariesUseCase(diaryRepository)
    }

    @Provides
    fun provideGetDiaryListDaysUseCase(
        diaryRepository: DiaryRepository,
        plantTaskRepository: PlantTaskRepository,
        wateringLogRepository: WateringLogRepository
    ): GetDiaryListDaysUseCase {
        return GetDiaryListDaysUseCase(diaryRepository, plantTaskRepository, wateringLogRepository)
    }

    @Provides
    fun provideUpdateDiaryUseCase(
        diaryRepository: DiaryRepository
    ): UpdateDiaryUseCase {
        return UpdateDiaryUseCase(diaryRepository)
    }

    /* Export UseCases */
    @Provides
    fun provideGetDiaryExportDaysUseCase(
        diaryRepository: DiaryRepository,
        wateringLogRepository: WateringLogRepository,
        plantTaskRepository: PlantTaskRepository
    ): GetDiaryExportDaysUseCase {
        return GetDiaryExportDaysUseCase(diaryRepository, wateringLogRepository, plantTaskRepository)
    }

    @Provides
    fun provideGetExportDateRangeUseCase(
        diaryRepository: DiaryRepository,
        wateringLogRepository: WateringLogRepository,
        plantTaskRepository: PlantTaskRepository
    ): GetExportDateRangeUseCase {
        return GetExportDateRangeUseCase(diaryRepository, wateringLogRepository, plantTaskRepository)
    }

    @Provides
    fun provideGenerateExportUseCase(exportRepository: ExportRepository): GenerateExportUseCase {
        return GenerateExportUseCase(exportRepository)
    }

    @Provides
    fun provideGetExportedFilesUseCase(exportRepository: ExportRepository): GetExportedFilesUseCase {
        return GetExportedFilesUseCase(exportRepository)
    }

    @Provides
    fun provideDeleteExportedFileUseCase(exportRepository: ExportRepository): DeleteExportedFileUseCase {
        return DeleteExportedFileUseCase(exportRepository)
    }

    /* Preference UseCases */
    @Provides
    fun provideGetPlantListSortOrderUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): GetPlantListSortOrderUseCase {
        return GetPlantListSortOrderUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideSetPlantListSortOrderUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): SetPlantListSortOrderUseCase {
        return SetPlantListSortOrderUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideGetDiaryListViewOptionUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): GetDiaryListViewOptionUseCase {
        return GetDiaryListViewOptionUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideSetDiaryListSortOrderUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): SetDiaryListSortOrderUseCase {
        return SetDiaryListSortOrderUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideSetDiaryListPeriodUnitUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): SetDiaryListPeriodUnitUseCase {
        return SetDiaryListPeriodUnitUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideGetIsChildUserUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): GetIsChildUserUseCase {
        return GetIsChildUserUseCase(userPreferenceRepository)
    }

    @Provides
    fun provideSetIsChildUserUseCase(
        userPreferenceRepository: UserPreferenceRepository
    ): SetIsChildUserUseCase {
        return SetIsChildUserUseCase(userPreferenceRepository)
    }
}