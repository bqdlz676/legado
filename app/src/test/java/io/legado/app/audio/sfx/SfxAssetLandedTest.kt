package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxAssetRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D27 音效资产落档守护（纯 JVM，读源盘目录）。
 *
 * 单轨收口后把守口径：
 * ① 12 个可播键逐条经 [SfxAssetRegistry.assetPath] 解析到 `assets/sfx/{suffix}.wav`，
 *    文件真实存在、非空，且 12 条路径互不重复；
 * ② 两项静音条目按规格本就没有音频，对应 wav 不得随包落档；
 * ③ `app/src/main/res/raw/` 下不得再有 `ink_*.ogg` 旧休眠轨（谁误加回 ogg 轨，这里直接红）。
 *
 * 路径全部由注册表 / 键位常量派生，不在本测试另写一份 wav 文件名字面量副本。
 */
class SfxAssetLandedTest {

    @Test
    fun `十二可播条目对应的 wav 资产在 assets_sfx 下真实落档且互不重复`() {
        val root = repositoryRoot()
        val assetsDir = File(root, "app/src/main/assets")
        val resolved = SfxAssetKeys.PLAYABLE.map { key ->
            val path = SfxAssetRegistry.assetPath(key)
            assertNotNull("可播键必须解析出资产路径: $key", path)
            key to path!!
        }

        resolved.forEach { (key, path) ->
            val file = File(assetsDir, path)
            assertTrue("随包 wav 缺失：${file.relativeTo(root).invariantSeparatorsPath}", file.isFile)
            assertTrue("随包 wav 为空: $path", file.length() > 0L)
            assertTrue("音效短轨必须走 wav: $path", path.endsWith(".wav"))
        }

        val paths = resolved.map { it.second }
        assertEquals("12 条资产路径不得重复", 12, paths.toSet().size)

        val onDiskWav = File(assetsDir, "sfx")
            .listFiles { f -> f.isFile && f.name.endsWith(".wav") }
            .orEmpty()
        assertEquals("assets/sfx 随包 wav 必须为 12 段", 12, onDiskWav.size)
    }

    @Test
    fun `两项静音条目按规格不挂随包 wav 资产`() {
        val root = repositoryRoot()
        val assetsDir = File(root, "app/src/main/assets")
        SfxAssetKeys.SILENT.forEach { key ->
            val path = SfxAssetRegistry.assetPath(key)
            assertNotNull("静音键也应能做路径形态解析: $key", path)
            assertFalse(
                "静音条目不得随包落档 wav: $key -> $path",
                File(assetsDir, path!!).exists(),
            )
        }
    }

    @Test
    fun `res_raw 下不再有 ink 前缀的 ogg 休眠轨`() {
        val root = repositoryRoot()
        val rawDir = File(root, "app/src/main/res/raw")
        assertTrue("raw 目录必须可读: ${rawDir.absolutePath}", rawDir.isDirectory)
        val dormantOgg = rawDir.listFiles { f ->
            f.isFile && f.name.startsWith("ink_") && f.name.endsWith(".ogg")
        }.orEmpty()
        assertEquals("旧 ogg 休眠轨必须已整体移除", emptyList<File>(), dormantOgg.toList())
    }

    /** 从测试工作目录向上走到含 `app/src/main` 的仓库根；与既有打包守护测试同族。 */
    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
