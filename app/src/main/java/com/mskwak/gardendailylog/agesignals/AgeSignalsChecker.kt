package com.mskwak.gardendailylog.agesignals

import android.app.Activity
import android.content.Context
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsManager
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.ApplicableAgeFeaturesRequest
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.ApplicableAgeFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AgeSignalsChecker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager: AgeSignalsManager by lazy { AgeSignalsManagerFactory.create(context) }
    private val hasChecked = AtomicBoolean(false)

    /** 프로세스당 1회만 확인한다. 이미 확인했으면 null */
    suspend fun check(activity: Activity): AgeSignalsOutcome? {
        if (!hasChecked.compareAndSet(false, true)) return null
        return try {
            val features = manager.getApplicableAgeFeatures(ApplicableAgeFeaturesRequest.builder().build())
                .await()
                .features()
            // 규제 지역 밖에선 Play 공유 프롬프트를 띄우지 않기 위해 요청하지 않는다
            if (ApplicableAgeFeature.MANDATORY_SHARING !in features) {
                return AgeSignalsOutcome.NotRegulated
            }

            val access = manager.requestAgeSignalsAccess(
                AgeSignalsAccessRequest.builder().setActivity(activity).build()
            ).await()
            if (access.ageSignalsStatus() != AgeSignalsStatus.SHARED) {
                return AgeSignalsOutcome.Undetermined
            }

            val result = manager.checkAgeSignals(AgeSignalsRequest.builder().build()).await()
            AgeSignalsOutcome.Shared(result.ageUpper())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 사이드로드/디버그 빌드의 APP_NOT_OWNED 등은 정상이라 e가 아닌 w로 남긴다
            Timber.w(e, "Age Signals 확인 실패")
            AgeSignalsOutcome.Undetermined
        }
    }
}
