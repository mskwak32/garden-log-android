package com.mskwak.gardendailylog

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import com.mskwak.common_ui.theme.GardenLogTheme
import com.mskwak.domain.repository.AlarmSyncRepository
import com.mskwak.domain.usecase.alarm.HasActiveAlarmsUseCase
import com.mskwak.domain.usecase.preference.GetIsChildUserUseCase
import com.mskwak.domain.usecase.preference.SetIsChildUserUseCase
import com.mskwak.gardendailylog.agesignals.AgeSignalsChecker
import com.mskwak.gardendailylog.agesignals.AgeSignalsDecision
import com.mskwak.gardendailylog.ui.MainScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var ageSignalsChecker: AgeSignalsChecker

    @Inject
    lateinit var getIsChildUserUseCase: GetIsChildUserUseCase

    @Inject
    lateinit var setIsChildUserUseCase: SetIsChildUserUseCase

    @Inject
    lateinit var alarmSyncRepository: AlarmSyncRepository

    @Inject
    lateinit var hasActiveAlarmsUseCase: HasActiveAlarmsUseCase

    // 복원 후 첫 실행에서 정확한 알람 권한 안내가 필요한지 여부
    private val exactAlarmPromptNeeded = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        updateChildUserByAgeSignals()
        checkExactAlarmPrompt()
        // 최근 앱 목록에서 재실행된 경우 이전 알림의 상세 화면을 다시 열지 않음
        val launchedFromHistory =
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val initialPlantId = intent.getIntExtra(EXTRA_PLANT_ID, -1)
            .takeIf { it != -1 && !launchedFromHistory }
        setContent {
            GardenLogTheme {
                MainScreen(
                    initialPlantId = initialPlantId,
                    openAppSetting = ::openAppSetting,
                    showExactAlarmPrompt = exactAlarmPromptNeeded.value,
                    onExactAlarmPromptShown = ::markExactAlarmPrompted,
                    onExactAlarmPromptDismiss = { exactAlarmPromptNeeded.value = false }
                )
            }
        }
    }

    // 복원 직후(알람 미동기화)인데 정확한 알람 권한이 없고 등록할 알람이 있을 때만 안내한다. 한 번 묻고 나면 다시 묻지 않는다.
    private fun checkExactAlarmPrompt() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        lifecycleScope.launch {
            val needed = withContext(Dispatchers.IO) {
                !alarmSyncRepository.isAlarmSynced() &&
                    !alarmSyncRepository.isExactAlarmPrompted() &&
                    getSystemService<AlarmManager>()?.canScheduleExactAlarms() == false &&
                    hasActiveAlarmsUseCase()
            }
            exactAlarmPromptNeeded.value = needed
        }
    }

    // 다이얼로그를 띄우는 시점에 표식을 남겨 이후 실행에서는 묻지 않게 한다.
    private fun markExactAlarmPrompted() {
        lifecycleScope.launch(Dispatchers.IO) {
            alarmSyncRepository.markExactAlarmPrompted()
        }
    }

    // 콜드 스타트마다 연령 신호를 확인해 13세 미만 여부를 갱신한다(AB 1043 대응). 프로세스당 1회만 실행된다.
    private fun updateChildUserByAgeSignals() {
        lifecycleScope.launch {
            val outcome = ageSignalsChecker.check(this@MainActivity) ?: return@launch
            val current = getIsChildUserUseCase().first()
            setIsChildUserUseCase(AgeSignalsDecision.next(current, outcome))
        }
    }

    private fun openAppSetting() {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:$packageName".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }.also {
            startActivity(it)
        }
    }

    companion object {
        const val EXTRA_PLANT_ID = "extra_plant_id"

        // data URI는 알림마다 고유해야 PendingIntent가 서로 덮어써지지 않음
        fun createPlantDetailIntent(context: Context, plantId: Int, data: Uri): Intent {
            return Intent(context, MainActivity::class.java).apply {
                this.data = data
                putExtra(EXTRA_PLANT_ID, plantId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        }
    }
}