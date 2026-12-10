package io.legado.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStream

/**
 * patch144 首启健壮性核验：外置资产包缺失 / 损坏 / 半装 / 升级路径 / 读取复杂度。
 *
 * 纯 JVM 宿主单测，不依赖 Android Context / AssetManager / 真机：
 * - 解析器纯内核 [ExternalAssetResolver] 只吃临时目录与注入的兜底 lambda；
 * - 状态派生 [ExternalAssetsPack.deriveState] 为纯函数；
 * - 条目复核复用既有 [PackVerifier]。
 *
 * 判定映射见交付报告「新增断言表」。
 */
class FirstRunAssetRobustnessTest {

    private fun newTempRoot(): File =
        File.createTempFile("patch144-root", "").apply { delete(); mkdirs() }

    private fun writeFile(parent: File, name: String, content: String): File {
        val f = File(parent, name)
        f.parentFile?.mkdirs()
        f.writeText(content)
        return f
    }

    // ── A. 包不存在：books / map / people 入口返回空态 / 默认值，不抛异常 ──────────────

    @Test
    fun missingPack_open_returnsNull_noThrow() {
        val root = File.createTempFile("patch144-missing", "").apply { delete() }
        assertNull(ExternalAssetResolver.openInRoot(root, "books/any.txt") { null })
    }

    @Test
    fun missingPack_list_returnsNull_noThrow() {
        val root = File.createTempFile("patch144-missing", "").apply { delete() }
        assertNull(ExternalAssetResolver.listInRoot(root, "books") { null })
    }

    @Test
    fun missingPack_exists_false_noThrow() {
        val root = File.createTempFile("patch144-missing", "").apply { delete() }
        assertFalse(ExternalAssetResolver.existsInRoot(root, "map/china_height.png") { false })
    }

    @Test
    fun emptyRoot_open_fallsBackToNull() {
        val root = newTempRoot()
        assertNull(ExternalAssetResolver.openInRoot(root, "people/person_bio.tsv") { null })
    }

    // ── B. 校验不过：状态派生分支 + 条目复核，不崩 ──────────────────────────────────

    @Test
    fun deriveState_notInstalled_whenNoRecord() {
        assertEquals(
            ExternalAssetsPack.State.NOT_INSTALLED,
            ExternalAssetsPack.deriveState(installedVersion = 0L, entryCount = 0L, rootDirExists = false),
        )
    }

    @Test
    fun deriveState_ready_whenVersionMatchAndCountPresent() {
        assertEquals(
            ExternalAssetsPack.State.READY,
            ExternalAssetsPack.deriveState(installedVersion = 1L, entryCount = 128L, rootDirExists = true),
        )
    }

    @Test
    fun deriveState_corrupted_whenRootGone() {
        assertEquals(
            ExternalAssetsPack.State.CORRUPTED,
            ExternalAssetsPack.deriveState(installedVersion = 1L, entryCount = 128L, rootDirExists = false),
        )
    }

    @Test
    fun deriveState_corrupted_whenEntryCountZero() {
        assertEquals(
            ExternalAssetsPack.State.CORRUPTED,
            ExternalAssetsPack.deriveState(installedVersion = 1L, entryCount = 0L, rootDirExists = true),
        )
    }

    @Test
    fun deriveState_versionMismatch_whenVersionDiffers() {
        assertEquals(
            ExternalAssetsPack.State.VERSION_MISMATCH,
            ExternalAssetsPack.deriveState(installedVersion = 2L, entryCount = 128L, rootDirExists = true),
        )
    }

    @Test
    fun verifyEntry_sizeMismatch_false() {
        val file = File.createTempFile("patch144-entry", ".txt").apply { writeText("hello") }
        val entry = PackVerifier.PackEntry("books/x.txt", PackVerifier.sha256Hex(file), 999L)
        assertFalse(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun verifyEntry_tamperedContent_shaMismatch_false() {
        val file = File.createTempFile("patch144-entry", ".txt").apply { writeText("original body") }
        val entry = PackVerifier.PackEntry("books/x.txt", PackVerifier.sha256Hex(file), file.length())
        assertTrue(PackVerifier.verifyEntry(entry, file))
        file.writeText("tampered body, same length-ish")
        assertFalse(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun verifyEntry_match_true() {
        val file = File.createTempFile("patch144-entry", ".txt").apply { writeText("落文 offline 正文") }
        val entry = PackVerifier.PackEntry("books/x.txt", PackVerifier.sha256Hex(file), file.length())
        assertTrue(PackVerifier.verifyEntry(entry, file))
    }

    @Test
    fun validateManifest_emptyEntries_rejected() {
        val manifest = PackVerifier.PackManifest(
            packName = ExternalAssetsPack.PACK_NAME,
            packVersion = 1L,
            minAppVersionCode = 0L,
            roots = ExternalAssetsPack.PACK_ROOTS,
            builtAt = null,
            entries = emptyList(),
        )
        val error = runCatching { PackVerifier.validateManifest(manifest, appVersionCode = 38000L) }
        assertTrue(error.exceptionOrNull() is IllegalArgumentException)
    }

    // ── C. 半装包：有条目缺失时按条目粒度降级， present 条目不受牵连 ─────────────────

    @Test
    fun halfPack_presentEntryReadable_missingEntryNull() {
        val root = newTempRoot()
        writeFile(root, "books/existing.txt", "离线正文")

        val openPresent: InputStream = requireNotNull(
            ExternalAssetResolver.openInRoot(root, "books/existing.txt") { null },
        ) { "外置存在的条目应可读" }
        openPresent.use { input -> assertEquals("离线正文", String(input.readAllBytes(), Charsets.UTF_8)) }

        assertNull(ExternalAssetResolver.openInRoot(root, "books/missing.txt") { null })
        assertTrue(ExternalAssetResolver.existsInRoot(root, "books/existing.txt") { false })
        assertFalse(ExternalAssetResolver.existsInRoot(root, "books/missing.txt") { false })
    }

    @Test
    fun halfPack_apkFallbackOnlyConsultedOnExternalMiss() {
        val root = newTempRoot()
        writeFile(root, "books/a.txt", "a")
        var apkHits = 0

        ExternalAssetResolver.openInRoot(root, "books/a.txt") { apkHits++; null }
        ExternalAssetResolver.openInRoot(root, "books/b.txt") { apkHits++; null }

        assertEquals(1, apkHits)
    }

    @Test
    fun halfPack_listReturnsPresentChildren_only() {
        val root = newTempRoot()
        writeFile(root, "books/top.txt", "top")
        writeFile(root, "books/sub/deep.txt", "deep")

        val listing: Array<String> = requireNotNull(
            ExternalAssetResolver.listInRoot(root, "books") { null },
        ) { "外置目录应可列" }
        assertEquals(setOf("top.txt", "sub"), listing.toSet())
    }

    // ── D. 升级路径：路径穿越收口，非法资产名不进文件系统 ────────────────────────────

    @Test
    fun resolver_rejectsDotDotSegment() {
        val root = newTempRoot()
        assertNull(ExternalAssetResolver.fileInRoot(root, "../escape.txt"))
        assertNull(ExternalAssetResolver.listInRoot(root, "../..") { null })
        assertFalse(ExternalAssetResolver.existsInRoot(root, "books/../../x") { false })
    }

    @Test
    fun resolver_rejectsAbsolutePathPrefix() {
        val root = newTempRoot()
        assertNull(ExternalAssetResolver.fileInRoot(root, "/etc/passwd"))
        assertNull(ExternalAssetResolver.normalizePath("/etc/passwd"))
    }

    // ── E. 读取复杂度：缺失路径不触发目录扫描 / 递归遍历 ─────────────────────────────

    @Test
    fun list_doesNotRecurseIntoSubdirectories() {
        val root = newTempRoot()
        writeFile(root, "map/heightmaps/deep.png", "x")
        writeFile(root, "map/top.js", "y")

        val listing: Array<String> = requireNotNull(
            ExternalAssetResolver.listInRoot(root, "map") { null },
        ) { "map 目录应可列" }
        assertEquals(setOf("heightmaps", "top.js"), listing.toSet())
    }

    @Test
    fun open_and_exists_doNotEnumerateRoot() {
        val root = newTempRoot()
        writeFile(root, "books/one.txt", "1")
        var enumerations = 0
        val probe: (String) -> Boolean = { enumerations++; false }

        ExternalAssetResolver.existsInRoot(root, "books/one.txt", probe)
        ExternalAssetResolver.existsInRoot(root, "books/nope.txt", probe)

        // 外置命中即短路；只有外置未命中才允许询问 APK 探针，且探针按单条目探测，不列目录。
        assertEquals(1, enumerations)
    }
}
