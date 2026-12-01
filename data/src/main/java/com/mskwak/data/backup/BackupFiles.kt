package com.mskwak.data.backup

internal object BackupFiles {
    // noBackupFilesDir 아래
    const val RESTORE_STAGING = "restore_staging"
    const val RESTORE_PENDING = "restore_pending"
    const val ALARM_SYNCED = "alarm_synced"
    const val EXACT_ALARM_PROMPTED = "exact_alarm_prompted"

    // filesDir 아래
    const val PICTURE_DIR = "plantPicture"

    const val FORMAT_VERSION = 1
}
