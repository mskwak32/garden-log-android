package com.mskwak.database

import java.io.File

interface DatabaseFileSource {
    /** 현재 DB 파일(garden.db). */
    fun databaseFile(): File

    /** WAL 내용을 본 파일에 반영해, 파일 복사만으로 일관된 백업이 되게 한다. */
    suspend fun checkpoint()

    /** 파일 헤더의 user_version(스키마 버전). Room을 거치지 않고 읽는다. 읽을 수 없으면 null. */
    fun readUserVersion(file: File): Int?

    /** 지정 파일을 현재 앱과 같은 마이그레이션으로 연다. 호출자가 close 책임. */
    fun openAt(file: File): GardenDatabase

    /** PRAGMA integrity_check 결과가 ok인지. */
    suspend fun integrityCheck(db: GardenDatabase): Boolean

    /** 현재 앱의 DB 스키마 버전. */
    val currentVersion: Int
}
