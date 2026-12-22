package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxAssetRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D27 音效包体预算守护（AUDIO-EXIST-01）：随包 sfx 资产总字节 ≤ 2MB，
 * 12 个可播键逐条解析到非空 wav。纯 JVM，读源盘目录。
 */
class SfxPackageBudgetTest {

    /** 音效包体上限：2MB。 */
    private val budgetBytes: Long = 2L * 1024L * 1024L

    @Test
    fun `音效包总体积不超过 2MB`() {
        val root = repositoryRoot()
        val sfxDir = File(root, "app/src/main/assets/sfx")
        assertTrue("sfx 目录必须存在: ${sfxDir.absolutePath}", sfxDir.isDirectory)

        val wavs = sfxDir.listFiles { f -> f.isFile && f.name.endsWith(".wav") }.orEmpty()
        val total = wavs.sumOf { it.length() }
        assertTrue(
            "音效包 ${total / 1024}KB 超出 2MB 预算: ${wavs.joinToString { it.name }}",
            total <= budgetBytes,
        )
    }

    @Test
    fun `可播键资产逐条非空且路径互不重复`() {
        val root = repositoryRoot()
        val assetsDir = File(root, "app/src/main/assets")
        val resolved = SfxAssetKeys.PLAYABLE.map { key ->
            val path = SfxAssetRegistry.assetPath(key)
            requireNotNull(path) { "可播键必须解析出资产路径: $key" }
            key to path
        }
        resolved.forEach { (key, path) ->
            val file = File(assetsDir, path)
            assertTrue("随包 wav 缺失: $path", file.isFile)
            assertTrue("随包 wav 为空: $path", file.length() > 0L)
        }
        assertEquals("14 条资产路径不得重复", 14, resolved.map { it.second }.toSet().size)
    }

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
