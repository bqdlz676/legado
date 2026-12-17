package io.legado.app.ui.codex

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 法典屏 / 换源比较屏字体槽位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏内联平台 Serif 族字面量一律收口到 [io.legado.app.ui.book.read.ink.InkFonts]
 * 标题 / 正文槽位；本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 内联字面量；
 * ② 两文件都引用 InkFonts 槽位。
 *
 * 根解析兼容两种 cwd：CI 仓库根（app/src/main/java）与模块根（src/main/java）。
 */
class CodexCompareFamilyGuardTest {

    @Test
    fun `两屏源码不含内联平台 Serif 与 SansSerif 族字面量`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("字体族必须收口到 InkFonts 槽位：$violations", violations.isEmpty())
    }

    @Test
    fun `两屏源码均引用 InkFonts 槽位`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts")
        }
        assertTrue("两屏族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/codex/InkCodexScreen.kt",
            "io/legado/app/ui/book/search/SourceCompareSheet.kt",
        )
    }
}
