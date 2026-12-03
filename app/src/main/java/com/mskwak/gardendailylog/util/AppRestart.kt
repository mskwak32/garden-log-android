package com.mskwak.gardendailylog.util

import android.content.Context
import android.content.Intent

fun restartApp(context: Context) {
    val component = context.packageManager
        .getLaunchIntentForPackage(context.packageName)?.component ?: return
    // 복원 파일은 다음 프로세스 시작 시 DB를 열기 전에 적용되므로 프로세스를 새로 띄운다
    context.startActivity(Intent.makeRestartActivityTask(component))
    Runtime.getRuntime().exit(0)
}
