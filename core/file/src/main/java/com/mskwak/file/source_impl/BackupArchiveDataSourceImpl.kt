package com.mskwak.file.source_impl

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import com.mskwak.file.ArchiveEntry
import com.mskwak.file.ArchiveSource
import com.mskwak.file.BackupArchiveDataSource
import com.mskwak.file.BackupArchiveNames
import com.mskwak.file.InvalidArchiveException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

internal class BackupArchiveDataSourceImpl @Inject constructor(
    application: Application
) : BackupArchiveDataSource {
    private val resolver = application.contentResolver

    override suspend fun write(
        uri: Uri,
        entries: List<ArchiveEntry>,
        onProgress: (done: Int, total: Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val out = resolver.openOutputStream(uri, "wt")
            ?: throw IOException("cannot open output stream: $uri")
        // manifest는 호출자가 항상 마지막 엔트리로 넘긴다. 잘린 파일은 manifest가 없어 손상으로 판정된다.
        ZipOutputStream(out.buffered()).use { zip ->
            val buffer = ByteArray(BUFFER_SIZE)
            entries.forEachIndexed { index, entry ->
                currentCoroutineContext().ensureActive()
                zip.setLevel(if (entry.compress) Deflater.DEFAULT_COMPRESSION else Deflater.NO_COMPRESSION)
                zip.putNextEntry(ZipEntry(entry.name))
                when (val source = entry.source) {
                    is ArchiveSource.FromBytes -> zip.write(source.bytes)
                    is ArchiveSource.FromFile -> FileInputStream(source.file).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            currentCoroutineContext().ensureActive()
                            zip.write(buffer, 0, read)
                        }
                    }
                }
                zip.closeEntry()
                onProgress(index + 1, entries.size)
            }
        }
    }

    override suspend fun extract(
        uri: Uri,
        targetDir: File,
        onProgress: (readBytes: Long, totalBytes: Long?) -> Unit
    ): List<String> = withContext(Dispatchers.IO) {
        val total = size(uri)
        val input = resolver.openInputStream(uri)
            ?: throw IOException("cannot open input stream: $uri")
        input.use {
            extractStream(it, targetDir) { read -> onProgress(read, total) }
        }
    }

    override fun size(uri: Uri): Long? = try {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private class CountingInputStream(
        input: InputStream,
        private val onRead: (Long) -> Unit
    ) : FilterInputStream(input) {
        private var count = 0L

        override fun read(): Int = super.read().also { if (it >= 0) add(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) add(it.toLong()) }

        override fun skip(n: Long): Long = super.skip(n).also { if (it > 0) add(it) }

        override fun markSupported(): Boolean = false

        private fun add(n: Long) {
            count += n
            onRead(count)
        }
    }

    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val PICTURE_PREFIX = BackupArchiveNames.PICTURE_DIR + "/"

        /**
         * 허용된 이름만 targetDir 아래에 푼다. 스트림은 호출자가 닫는다.
         * 위반/손상 시 InvalidArchiveException(이미 푼 파일 정리는 호출자 책임).
         */
        internal fun extractStream(
            input: InputStream,
            targetDir: File,
            onRead: (Long) -> Unit
        ): List<String> {
            val extracted = mutableListOf<String>()
            val seen = HashSet<String>()
            val rootPath = targetDir.canonicalPath + File.separator
            val buffer = ByteArray(BUFFER_SIZE)
            try {
                val zip = ZipInputStream(CountingInputStream(input, onRead))
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (entry.isDirectory) {
                        // 사진 디렉터리 엔트리만 무시 허용
                        if (name == PICTURE_PREFIX) continue
                        throw InvalidArchiveException("unexpected directory entry: $name")
                    }
                    if (!isAllowedName(name)) throw InvalidArchiveException("entry not allowed: $name")
                    if (!seen.add(name)) throw InvalidArchiveException("duplicate entry: $name")

                    val dest = File(targetDir, name)
                    // Zip Slip 이중 방어: 정규화한 경로가 targetDir 밖이면 거부
                    if (!dest.canonicalPath.startsWith(rootPath)) {
                        throw InvalidArchiveException("entry escapes target dir: $name")
                    }
                    dest.parentFile?.mkdirs()
                    FileOutputStream(dest).use { out ->
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                    extracted += name
                }
            } catch (e: InvalidArchiveException) {
                throw e
            } catch (e: ZipException) {
                throw InvalidArchiveException("corrupted zip", e)
            } catch (e: EOFException) {
                throw InvalidArchiveException("truncated zip", e)
            }
            return extracted
        }

        private fun isAllowedName(name: String): Boolean {
            if (name == BackupArchiveNames.DATABASE || name == BackupArchiveNames.MANIFEST) return true
            if (!name.startsWith(PICTURE_PREFIX)) return false
            val fileName = name.removePrefix(PICTURE_PREFIX)
            return fileName.isNotEmpty() &&
                '/' !in fileName && '\\' !in fileName && ".." !in fileName
        }
    }
}
