package io.legado.app.ui.book

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 两屏面裸字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 搜索预览面板与朗读面板内不再内联 FontFamily.Serif / FontFamily.SansSerif 字面量，
 * 族选择一律经 io.legado.app.ui.book.read.ink.InkFonts 槽位取用。双向守护：
 * ① 两文件不再出现裸 Serif / SansSerif 族字面量；
 * ② 两文件均引用 InkFonts 槽位。
 *
 * 根解析兼容两种 cwd：CI 仓库根（/home/runner/work/legado/legado，候选 app/src/main/java）
 * 与模块目录（候选 src/main/java），逐个落到首个真实存在源码的基目录。
 */
class ReadConfigFamilyGuardTest {

    @Test
    fun `sources carry no inline serif or sans serif family literal`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("两屏面不得内联裸族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts")) violations.add("$relative 未引用 InkFonts")
        }
        assertTrue("两屏面族选择必须走 InkFonts 槽位：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("."),
        ).first { base -> File(base, sources.first()).isFile }
    }

    private companion object {
        val sources = listOf(
            "io/legado/app/ui/config/preview/SearchPreviewSheets.kt",
            "io/legado/app/ui/book/read/config/ReadAloudPanel.kt",
        )
    }
}
