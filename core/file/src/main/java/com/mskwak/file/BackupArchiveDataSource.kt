package com.mskwak.file

import android.net.Uri
import java.io.File

interface BackupArchiveDataSource {
    /** entries를 순서대로 zip으로 쓴다. 스트림 하나로 바로 쓴다(임시 파일 없음). */
    suspend fun write(uri: Uri, entries: List<ArchiveEntry>, onProgress: (done: Int, total: Int) -> Unit)

    /**
     * zip을 targetDir 아래에 푼다. 허용되지 않은 이름(경로 탈출 `..`, 절대경로, 역슬래시, 허용 목록 밖)이 하나라도 있으면
     * InvalidArchiveException을 던진다(이미 푼 파일 정리는 호출자 책임). zip 형식이 깨졌으면 역시 InvalidArchiveException.
     * onProgress는 읽은 바이트 수와 전체 크기(모르면 null).
     * 반환: 푼 엔트리 이름 목록.
     */
    suspend fun extract(uri: Uri, targetDir: File, onProgress: (readBytes: Long, totalBytes: Long?) -> Unit): List<String>

    /** OpenableColumns.SIZE, 모르면 null. */
    fun size(uri: Uri): Long?
}

data class ArchiveEntry(
    val name: String,
    val source: ArchiveSource,
    /** false면 Deflater.NO_COMPRESSION 레벨(이미 압축된 JPEG용) */
    val compress: Boolean
)

sealed interface ArchiveSource {
    data class FromFile(val file: File) : ArchiveSource
    class FromBytes(val bytes: ByteArray) : ArchiveSource
}

class InvalidArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause)

object BackupArchiveNames {
    const val DATABASE = "garden.db"
    const val MANIFEST = "manifest.json"
    const val PICTURE_DIR = "plantPicture"
}
