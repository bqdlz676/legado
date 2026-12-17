package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书架预览面板字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 规格 SCREEN-SERIF-72：ShelfPreviewSheets.kt 内裸平台族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位；本测试以源码文本做双向守护：
 * ① 源码不再内联 `FontFamily.Serif` / `FontFamily.SansSerif`；
 * ② 源码经 InkFonts 槽位取族。
 * 根候选兼容 CI cwd `/home/runner/work/legado/legado` 与本地 app 模块目录两种工作目录；
 * relPath 相对源码根书写，避免前缀翻倍。
 */
class ShelfPreviewSheetsFamilyGuardTest {

    @Test
    fun `sheet source carries no inline serif or sans-serif literal`() {
        val source = readSource(SHEET_REL)
        assertFalse("源码不得内联 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("源码不得内联 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `sheet source resolves family through InkFonts slots`() {
        val source = readSource(SHEET_REL)
        assertTrue("源码必须经 InkFonts 槽位取族", source.contains("InkFonts."))
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
            ?: error("未定位到源码根目录（候选：app/src/main/java, src/main/java）")
    }

    private companion object {
        const val SHEET_REL = "io/legado/app/ui/config/preview/ShelfPreviewSheets.kt"
    }
}
