package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-76 守卫：SearchHistoryPanel 字体族必须收口到 InkFonts 槽位（纯 JVM 源码静态单测）。
 *
 * 不依赖 Android / Compose 运行时；只读取源码文本做双向断言：
 * ① 不得残留裸 `FontFamily.Serif` / `FontFamily.SansSerif` 字面量；
 * ② 必须经 `InkFonts.` 槽位取族（composeFamily / composeTitleFamily / composeSansFamily）。
 *
 * 根候选覆盖 CI 检出目录（cwd = /home/runner/work/legado/legado，含 app/src/main/java）
 * 与本地模块根（含 src/main/java）；relPath 相对 sourceRoot 写包路径，避免前缀翻倍。
 */
class SearchHistoryPanelFamilyGuardTest {

    @Test
    fun `history panel family resolves through InkFonts slots`() {
        val source = readSource(REL_PATH)
        assertFalse("不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
    }

    /** 读取源码文本；helper 返回 String，不在 File 上直接做 contains。 */
    private fun readSource(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("源码缺失：$relPath", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy { resolveSourceRoot() }

    private fun resolveSourceRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(
            File(cwd, "app/src/main/java"),
            File(cwd, "src/main/java"),
            File(cwd, "legado/app/src/main/java"),
        )
        return candidates.firstOrNull { it.isDirectory } ?: File(cwd, "app/src/main/java")
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/main/search/SearchHistoryPanel.kt"
    }
}
