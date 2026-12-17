package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 搜索页兜底组件字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SCREEN-SERIF-79：[io.legado.app.ui.main.search.SearchFallback] 内不再内联平台
 * `FontFamily.Serif` / `FontFamily.SansSerif` 字面量，标题与正文族一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位。本测试双向守护：
 * ① 源码不再出现内联 Serif / SansSerif 族字面量；
 * ② 源码经 InkFonts 槽位取族。
 *
 * 路径口径：relPath 相对 sourceRoot 书写，避免前缀翻倍（SCREEN-57 教训）；
 * 根候选兼容本地仓库与 CI cwd `/home/runner/work/legado/legado`。
 */
class SearchFallbackFamilyGuardTest {

    @Test
    fun `search fallback source carries no inline serif or sans family literal`() {
        val source = readSource(searchFallbackSource)
        assertFalse(
            "SearchFallback.kt 不得内联 FontFamily.Serif 字面量",
            source.contains("FontFamily.Serif"),
        )
        assertFalse(
            "SearchFallback.kt 不得内联 FontFamily.SansSerif 字面量",
            source.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `search fallback source resolves family through InkFonts slots`() {
        val source = readSource(searchFallbackSource)
        assertTrue(
            "SearchFallback.kt 必须经 InkFonts 槽位取族",
            source.contains("InkFonts."),
        )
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
        const val searchFallbackSource = "io/legado/app/ui/main/search/SearchFallback.kt"
    }
}
