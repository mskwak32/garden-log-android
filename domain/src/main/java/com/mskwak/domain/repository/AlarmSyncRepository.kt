package com.mskwak.domain.repository

/**
 * 기기 전용 마커 저장소.
 * D2D(기기 간 데이터 이전)로 옮겨지지 않는 저장소에 둔다.
 */
interface AlarmSyncRepository {
    fun isAlarmSynced(): Boolean
    fun markAlarmSynced()
    fun clearAlarmSynced()
    fun isExactAlarmPrompted(): Boolean
    fun markExactAlarmPrompted()
}
