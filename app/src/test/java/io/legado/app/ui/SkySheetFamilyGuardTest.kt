package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SkySheet 字体槽位收口护栏（SCREEN-SERIF-78，纯 JVM 源码静态单测）。
 *
 * 不依赖 Android / Compose 运行时，只读目标屏源码文本做双向守护：
 * ① SkySheet.kt 不再内联平台 FontFamily.Serif / FontFamily.SansSerif 族字面量；
 * ② 字体族一律经 io.legado.app.ui.book.read.ink.InkFonts 槽位取用。
 *
 * 源码根候选兼容两种 cwd：GitHub Actions 检出根 /home/runner/work/legado/legado，
 * 与本地仓库根；relPath 相对 sourceRoot 的 java 源码目录书写，避免前缀翻倍。
 */
class SkySheetFamilyGuardTest {

    @Test
    fun `sky sheet source resolves family through InkFonts slots`() {
        val source = readSource(REL_PATH)
        assertTrue(
            "SkySheet.kt 必须引用 InkFonts 槽位取族",
            source.contains("InkFonts."),
        )
    }

    @Test
    fun `sky sheet carries no inline serif or sans-serif family literal`() {
        val source = readSource(REL_PATH)
        assertTrue(
            "SkySheet.kt 不得内联 FontFamily.Serif / FontFamily.SansSerif 族字面量",
            !source.contains("FontFamily.Serif") && !source.contains("FontFamily.SansSerif"),
        )
    }

    private fun readSource(relative: String): String {
        // 根候选先 CI 检出根，再仓库根与模块目录；relPath 只写 java 包相对路径，
        // 不重复 app/src/main/java 前缀（SCREEN-57 前缀翻倍教训）。
        val roots = sequenceOf(
            File("/home/runner/work/legado/legado/app/src/main/java"),
            File("app/src/main/java"),
            File("src/main/java"),
        )
        val file = roots.map { File(it, relative) }.firstOrNull { it.isFile }
        assertTrue("源码缺失：$relative（cwd=${File(".").absolutePath}）", file != null)
        return file!!.readText()
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/map/globe/astro/ui/SkySheet.kt"
    }
}
