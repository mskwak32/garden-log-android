package com.mskwak.gardendailylog

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.analytics
import com.google.firebase.crashlytics.crashlytics
import com.mskwak.data.backup.PendingRestoreApplier
import com.mskwak.domain.usecase.picture.DeleteUnusedPicturesUseCase
import com.mskwak.domain.usecase.preference.GetIsChildUserUseCase
import com.mskwak.gardendailylog.alarm.AlarmSyncer
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltAndroidApp
class AppApplication : Application() {

    @Inject
    lateinit var deleteUnusedPicturesUseCase: DeleteUnusedPicturesUseCase

    @Inject
    lateinit var getIsChildUserUseCase: GetIsChildUserUseCase

    @Inject
    lateinit var alarmSyncer: AlarmSyncer

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        // DB를 열기 전에 예약된 복원을 적용하고, 준비 도중 남은 파일을 정리한다.
        // Hilt 주입은 super.onCreate()에서 일어나므로 이 호출은 주입된 객체를 쓰지 않는다.
        PendingRestoreApplier(this).run {
            applyIfPending()
            cleanUpStaleStaging()
        }
        super.onCreate()
        initTimber()
        initFirebase()
        cleanUpUnusedPictures()
        syncAlarms()
    }

    private fun initTimber() {
        if (BuildConfig.DEBUG) {
            Timber.plant(TimberDebugTree())
        } else {
            Timber.plant(TimberReleaseTree())
        }
    }

    private fun initFirebase() {
        FirebaseApp.initializeApp(applicationContext)
        Firebase.crashlytics.isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG
        observeAnalyticsCollection()
    }

    // 13세 미만으로 확인된 사용자는 Analytics 수집을 끈다. 판정값은 MainActivity에서 연령 신호로 갱신된다.
    private fun observeAnalyticsCollection() {
        appScope.launch {
            getIsChildUserUseCase().collect { isChild ->
                Firebase.analytics.setAnalyticsCollectionEnabled(!BuildConfig.DEBUG && !isChild)
            }
        }
    }

    // 삭제·교체·저장 실패 등으로 남은 사진 파일을 앱 시작 시 한 번 정리한다.
    private fun cleanUpUnusedPictures() {
        appScope.launch {
            try {
                deleteUnusedPicturesUseCase()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to delete unused pictures")
            }
        }
    }

    // 복원이나 재설치 직후처럼 알람이 아직 등록되지 않은 경우 한 번 재등록한다.
    private fun syncAlarms() {
        appScope.launch {
            try {
                alarmSyncer.syncIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to sync alarms")
            }
        }
    }
}
