package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 屏幕裸字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 收口口径：RelativityLabScreen / SearchResultCard 两文件内不再内联平台
 * Serif / SansSerif 族字面量，族选择一律经 [io.legado.app.ui.book.read.ink.InkFonts]
 * 的 Compose 槽位取用；Monospace 等宽槽位不在本护栏范围。
 */
class RelativitySearchCardFamilyGuardTest {

    @Test
    fun `screen sources carry no inline serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("屏幕组件不得内联平台 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `screen sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未经 InkFonts 槽位取族")
        }
        assertTrue("屏幕组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        // 候选顺序兼容本地单模块布局与 CI 布局（CI cwd 为仓库根，源码在 app/src/main/java）。
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val sources = listOf(
            "io/legado/app/ui/tool/relativity/RelativityLabScreen.kt",
            "io/legado/app/ui/card/SearchResultCard.kt",
        )
    }
}
