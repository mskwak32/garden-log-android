package com.mskwak.gardendailylog

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.analytics
import com.google.firebase.crashlytics.crashlytics
import com.mskwak.domain.usecase.picture.DeleteUnusedPicturesUseCase
import com.mskwak.domain.usecase.preference.GetIsChildUserUseCase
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

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        initTimber()
        initFirebase()
        cleanUpUnusedPictures()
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
}
