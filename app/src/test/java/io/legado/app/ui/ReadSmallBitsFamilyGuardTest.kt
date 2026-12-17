package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 朗读控制 / 批注 / 排版三小组件字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 四个阅读页小组件——朗读浮条 ReadAloudControls、批注下划线弹窗 UnderlineEditDialog、
 * 排版间距面板 ReadPaddingPanel、阅读信息模板面板 ReaderInfoTemplatePanel——的族选择
 * 一律走 [io.legado.app.ui.book.read.ink.InkFonts] 槽位：标题 composeTitleFamily、
 * 正文 composeFamily、无衬线 composeSansFamily；组件内不再内联平台 Serif / SansSerif
 * 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 四文件不再出现 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 四文件都经 InkFonts. 槽位取族；readSource 同时断言各目标文件存在。
 *
 * 路径口径：relPath 相对 sourceRoot 书写，避免 app/src/main/java 前缀翻倍；
 * 根候选同时兼容仓根（app/src/main/java）与 app 模块作 cwd（src/main/java）两种起点，
 * 覆盖 CI cwd `/home/runner/work/legado/legado`。
 */
class ReadSmallBitsFamilyGuardTest {

    @Test
    fun `四小组件源码不再内联平台 Serif 与 SansSerif 族字面量`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 Serif 字面量")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 SansSerif 字面量")
        }
        assertTrue("四小组件不得内联平台字体族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `四小组件源码经 InkFonts 槽位取族`() {
        val violations = mutableListOf<String>()
        screenSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("四小组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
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
        val screenSources = listOf(
            "io/legado/app/ui/book/read/ReadAloudControls.kt",
            "io/legado/app/ui/book/read/UnderlineEditDialog.kt",
            "io/legado/app/ui/book/read/config/ReadPaddingPanel.kt",
            "io/legado/app/ui/book/read/config/ReaderInfoTemplatePanel.kt",
        )
    }
}
