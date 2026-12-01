package com.mskwak.gardendailylog.alarm

import android.app.AlarmManager
import android.app.Application
import android.os.Build
import androidx.core.content.getSystemService
import com.mskwak.domain.repository.AlarmSyncRepository
import com.mskwak.domain.usecase.alarm.ResetAllAlarmsUseCase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 저장된 데이터 기준으로 알람을 다시 등록한다.
 * 쓰이는 곳: 앱 시작(D2D나 재설치 직후 1회), BootReceiver
 */
@Singleton
class AlarmSyncer @Inject constructor(
    private val application: Application,
    private val alarmSyncRepository: AlarmSyncRepository,
    private val resetAllAlarmsUseCase: ResetAllAlarmsUseCase
) {

    suspend fun syncIfNeeded() {
        if (!alarmSyncRepository.isAlarmSynced()) {
            resync()
        }
    }

    suspend fun resync() {
        resetAllAlarmsUseCase()
        // 권한이 없으면 등록이 조용히 건너뛰어지므로 표식을 남기지 않는다.
        // 그래야 다음 시작이나 권한이 허용됐을 때 다시 시도된다.
        if (canScheduleExactAlarms()) {
            alarmSyncRepository.markAlarmSynced()
        }
    }

    private fun canScheduleExactAlarms(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return application.getSystemService<AlarmManager>()?.canScheduleExactAlarms() == true
    }
}
