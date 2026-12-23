package io.legado.app.ui.main

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 人物详情 / 词典朗读预览两屏面字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏面的族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 单源槽位：
 * 标题 [InkFonts.composeTitleFamily]、正文 [InkFonts.composeFamily]、
 * 无衬线 [InkFonts.composeSansFamily]；组件内不再内联平台 Serif / SansSerif 族字面量。
 * ① 两文件不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都经 InkFonts 槽位取族。
 */
class PersonPreviewFamilyGuardTest {

    @Test
    fun `screen sources carry no inline platform family literal`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("两屏面不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `screen sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未经 InkFonts 槽位取族")
        }
        assertTrue("两屏面族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val screenSources = listOf(
            "io/legado/app/ui/main/PersonDetailComponents.kt",
            "io/legado/app/ui/config/preview/PreviewSheets.kt",
        )
    }
}
