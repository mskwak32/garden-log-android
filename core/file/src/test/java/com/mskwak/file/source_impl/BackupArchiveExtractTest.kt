package com.mskwak.file.source_impl

import com.mskwak.file.InvalidArchiveException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupArchiveExtractTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    // outer/target 구조로 만들어 targetDir 밖에 파일이 생기는지 감시한다.
    private lateinit var outer: File
    private lateinit var targetDir: File

    @Before
    fun setUp() {
        outer = tempFolder.newFolder("outer")
        targetDir = File(outer, "target").apply { mkdirs() }
    }

    @Test
    fun extractsAllowedEntriesAndIgnoresPictureDirectoryEntry() {
        val zip = zip(
            "plantPicture/" to null,
            "garden.db" to "db",
            "manifest.json" to "{}",
            "plantPicture/a.jpg" to "jpg"
        )

        val names = extract(zip)

        assertEquals(setOf("garden.db", "manifest.json", "plantPicture/a.jpg"), names.toSet())
        assertEquals("db", File(targetDir, "garden.db").readText())
        assertEquals("{}", File(targetDir, "manifest.json").readText())
        assertEquals("jpg", File(targetDir, "plantPicture/a.jpg").readText())
    }

    @Test
    fun rejectsParentTraversalName() = assertRejected("../evil.txt")

    @Test
    fun rejectsTraversalInsidePictureDir() = assertRejected("plantPicture/../../evil.txt")

    @Test
    fun rejectsAbsolutePath() = assertRejected("/tmp/evil")

    @Test
    fun rejectsNameOutsideAllowList() = assertRejected("other.txt")

    @Test
    fun rejectsDuplicateDatabaseEntry() {
        // ZipOutputStream은 중복 이름을 막으므로 같은 길이의 이름으로 만든 뒤 바이트를 치환한다.
        val zip = zip("garden.db" to "1", "garden.dx" to "2")
        val patched = String(zip, Charsets.ISO_8859_1).replace("garden.dx", "garden.db")
            .toByteArray(Charsets.ISO_8859_1)

        assertThrowsInvalid(patched)
        assertNothingOutsideTarget()
    }

    private fun assertRejected(name: String) {
        assertThrowsInvalid(zip("garden.db" to "db", name to "evil"))
        assertNothingOutsideTarget()
    }

    private fun assertThrowsInvalid(zip: ByteArray) {
        try {
            extract(zip)
            fail("InvalidArchiveException이 나야 함")
        } catch (e: InvalidArchiveException) {
            // 기대한 예외
        }
    }

    private fun assertNothingOutsideTarget() {
        assertEquals(listOf("target"), outer.list()!!.toList())
        assertEquals(listOf("outer"), tempFolder.root.list()!!.toList())
    }

    private fun extract(zip: ByteArray): List<String> =
        BackupArchiveDataSourceImpl.extractStream(ByteArrayInputStream(zip), targetDir) { }

    // content가 null이면 디렉터리 엔트리
    private fun zip(vararg entries: Pair<String, String?>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { out ->
            entries.forEach { (name, content) ->
                out.putNextEntry(ZipEntry(name))
                if (content != null) out.write(content.toByteArray())
                out.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
