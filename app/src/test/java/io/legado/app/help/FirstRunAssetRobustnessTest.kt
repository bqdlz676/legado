package io.legado.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * patch144 首启健壮性核验：外置资产包缺失 / 损坏 / 半装 / 升级路径 / 读取复杂度。
 *
 * 纯 JVM 宿主单测，不依赖 Android Context / AssetManager / 真机。生产侧可在 JVM
 * 直测的收口面为：
 *  - 清单 / 条目复核 [PackVerifier]（size + sha256 复核、清单级校验、路径安全）；
 *  - 包状态枚举与包级常量 [ExternalAssetsPack]；
 *  - APK assets 三棵资源树（books / map / people）的实际存在性分支。
 *
 * 解析链 [ExternalAssetResolver] 持有 Context，其 open / list / exists 行为由
 * 宿主集成侧覆盖；本类只断言落到 JVM 可核实的收口口径，不为不可达分支加 assume 跳过。
 */
class FirstRunAssetRobustnessTest {

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main/assets").isDirectory }
    }

    private fun assetFile(path: String): File =
        File(repositoryRoot(), "app/src/main/assets/$path")

    // ── A. 资源树存在性：三棵根目录在位，已知条目可读，明确缺条目不落文件 ──────────────

    @Test
    fun assetRootsPresent_inPackageAssets() {
        ExternalAssetsPack.PACK_ROOTS.forEach { root ->
            val dir = assetFile(root)
            assertTrue("资源根目录缺失：$root", dir.isDirectory)
        }
    }

    @Test
    fun knownPresentEntry_readable() {
        val entry = assetFile("books/_catalog.tsv")
        assertTrue("已知条目应在位：${entry.path}", entry.isFile)
        assertTrue(entry.readText().isNotBlank())
    }

    @Test
    fun missingEntry_absent_noThrow() {
        val missing = assetFile("books/offline-does-not-exist-9f3a.txt")
        assertFalse(missing.exists())
    }

    // ── B. 包状态枚举与常量：四态齐全，版本口令与资源根登记一致 ───────────────────────

    @Test
    fun stateEnumCoversInstalledReadyMismatchCorrupted() {
        assertEquals(
            setOf("NOT_INSTALLED", "READY", "VERSION_MISMATCH", "CORRUPTED"),
            ExternalAssetsPack.State.entries.map { it.name }.toSet(),
        )
    }

    @Test
    fun packConstantsRegisterExpectedVersionAndRoots() {
        assertEquals(1L, ExternalAssetsPack.EXPECTED_PACK_VERSION)
        assertTrue(ExternalAssetsPack.PACK_NAME.isNotBlank())
        assertEquals(listOf("books", "map", "people"), ExternalAssetsPack.PACK_ROOTS)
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
        file.writeText("ORIGINAL body")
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
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.validateManifest(manifest, appVersionCode = 38000L)
        }
    }

    // ── C. 半装包：present 条目在位可读，missing 条目不落文件，互不牵连 ────────────────

    @Test
    fun halfPack_presentEntryReadable_missingEntryAbsent() {
        val present = assetFile("people/person_bio.tsv")
        assertTrue("半装包 present 条目应在位：${present.path}", present.isFile)
        assertTrue(present.readText().isNotBlank())

        val missing = assetFile("people/person_bio-missing-9f3a.tsv")
        assertFalse(missing.exists())
    }

    // ── D. 升级 / 收口路径：路径穿越与绝对前缀被路径安全校验拦下 ────────────────────────

    @Test
    fun safePath_rejectsDotDotSegment() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.ensureSafePath("books/../../etc/passwd", ExternalAssetsPack.PACK_ROOTS)
        }
    }

    @Test
    fun safePath_rejectsAbsolutePathPrefix() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.ensureSafePath("/etc/passwd", ExternalAssetsPack.PACK_ROOTS)
        }
    }

    @Test
    fun safePath_rejectsOutsideRoot() {
        assertThrows(IllegalArgumentException::class.java) {
            PackVerifier.ensureSafePath("secret/key.txt", ExternalAssetsPack.PACK_ROOTS)
        }
    }

    @Test
    fun safePath_acceptsRootedEntry() {
        PackVerifier.ensureSafePath("map/campaigns/abc.json", ExternalAssetsPack.PACK_ROOTS)
    }

    // ── E. 读取复杂度：目录列举只回直接子项，不递归压平子树 ────────────────────────────

    @Test
    fun listReturnsDirectChildren_only() {
        val mapDir = assetFile("map")
        assertTrue(mapDir.isDirectory)
        val children = mapDir.list() ?: emptyArray()
        assertTrue(children.contains("heightmaps"))
        assertTrue(children.contains("china_height.png"))
        assertTrue(children.none { it.contains('/') })
    }
}
