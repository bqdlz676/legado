package io.legado.app.ui.book

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 阅读相关屏面字体族收口守卫（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两屏面——书内全文搜索 SearchContentScreen、页眉页脚面板 HeaderFooterPanel——
 * 族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] Compose 槽位
 * （composeTitleFamily / composeFamily / composeSansFamily），组件内不再内联平台
 * Serif / SansSerif 族字面量。本测试做负向 + 正向双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都引用 InkFonts 槽位。
 */
class BookPanelsFamilyGuardTest {

    @Test
    fun `panels carry no inline platform family literal`() {
        val violations = mutableListOf<String>()
        panelSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("两屏面不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `panels resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        panelSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    // 根解析多候选：本地 cwd 仓根（app/src/main/java）、仓内 src 直挂、CI cwd /home/runner/work/legado/legado；
    // 顺序取第一个真实存在的目录，避免在不同执行目录下误判源码缺失。
    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }

    private companion object {
        val panelSources = listOf(
            "io/legado/app/ui/book/searchContent/SearchContentScreen.kt",
            "io/legado/app/ui/book/read/headerfooter/HeaderFooterPanel.kt",
        )
    }
}
