package io.legado.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * patch132 外置资源包校验逻辑的宿主 JVM 单测（不依赖 Android Context）。
 *
 * 覆盖口径：清单解析、清单级校验、路径安全、条目 size+sha256 复核、幂等跳过判据。
 * 原有单测一条不删；本类只新增资源包相关用例。
 */
class ExternalAssetsPackTest {

    private fun manifestJson(entries: List<Map<String, Any>> = emptyList()): String = """
        {
          "packName": "${ExternalAssetsPack.PACK_NAME}",
          "packVersion": 1,
          "minAppVersionCode": 38000,
          "roots": ["books", "map", "people"],
          "builtAt": "2026-12-09T12:00:00+08:00",
          "entries": ${com.google.gson.Gson().toJson(entries)}
        }
    """.trimIndent()

    @Test
    fun parseManifest_valid_fieldsRead() {
        val entry = mapOf("path" to "books/abc.txt", "sha256" to "ABCD", "size" to 12L)
        val manifest = PackVerifier.parseManifest(manifestJson(listOf(entry)))
        assertEquals(ExternalAssetsPack.PACK_NAME, manifest.packName)
        assertEquals(1L, manifest.packVersion)
        assertEquals(38000L, manifest.minAppVersionCode)
        assertEquals(1, manifest.entries.size)
        assertEquals("books/abc.txt", manifest.entries.first().path)
        assertEquals("abcd", manifest.entries.first().sha256)
    }

    @Test
    fun parseManifest_missingEntries_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.parseManifest(
                """
                { "packName": "${ExternalAssetsPack.PACK_NAME}", "packVersion": 1, "roots": [] }
                """.trimIndent(),
            )
        }
    }

    @Test
    fun validateManifest_appVersionTooLow_throws() {
        val manifest = PackVerifier.parseManifest(manifestJson(listOf()))
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.validateManifest(manifest, appVersionCode = 37999L)
        }
    }

    @Test
    fun validateManifest_wrongPackName_throws() {
        val bad = """
            { "packName": "other-pack", "packVersion": 1, "roots": [], "entries": [] }
        """.trimIndent()
        val manifest = PackVerifier.parseManifest(bad)
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.validateManifest(manifest, 38000L)
        }
    }

    @Test
    fun ensureSafePath_rejectsDotDot() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.ensureSafePath("books/../../etc/passwd", ExternalAssetsPack.PACK_ROOTS)
        }
    }

    @Test
    fun ensureSafePath_rejectsOutsideRoot() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.ensureSafePath("secret/key.txt", ExternalAssetsPack.PACK_ROOTS)
        }
    }

    @Test
    fun ensureSafePath_acceptsRootedEntry() {
        // 不应抛异常
        PackVerifier.ensureSafePath("map/campaigns/abc.json", ExternalAssetsPack.PACK_ROOTS)
    }

    @Test
    fun verifyEntry_sizeMismatch_false() {
        val file = File.createTempFile("pack-entry", ".txt").apply { writeText("hello") }
        val entry = PackVerifier.PackEntry("books/x.txt", PackVerifier.sha256Hex(file), 999L)
        assertFalse(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun verifyEntry_shaMismatch_false() {
        val file = File.createTempFile("pack-entry", ".txt").apply { writeText("hello") }
        val entry = PackVerifier.PackEntry("books/x.txt", "0".repeat(64), file.length())
        assertFalse(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun verifyEntry_match_true() {
        val file = File.createTempFile("pack-entry", ".txt").apply { writeText("落文 offline 正文") }
        val entry = PackVerifier.PackEntry("books/x.txt", PackVerifier.sha256Hex(file), file.length())
        assertTrue(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun sha256_emptyFile_knownVector() {
        val file = File.createTempFile("pack-empty", ".txt")
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            PackVerifier.sha256Hex(file),
        )
    }
}
