package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 规则订阅 / 分组编辑弹窗字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两个弹窗组件内不再内联平台 Serif / SansSerif 族字面量，族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题 composeTitleFamily /
 * 正文 composeFamily / 无衬线 composeSansFamily）。本测试以源码文本做双向守护：
 * ① 两文件不再出现 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 两文件都引用 InkFonts 槽位取族。
 */
class RuleSubGroupEditFamilyGuardTest {

    @Test
    fun `dialog sources carry no inline serif or sans serif family literal`() {
        val violations = mutableListOf<String>()
        dialogSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 仍内联 Serif 族")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 仍内联 SansSerif 族")
        }
        assertTrue("弹窗组件不得内联 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `dialog sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        dialogSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("弹窗组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    /** 读取源码全文为字符串；存在性断言作用于 File，后续断言一律作用于源码字符串。 */
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        // 兼容 CI 仓库根 cwd（app/src/main/java）与模块内 cwd（src/main/java）两种启动目录。
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val dialogSources = listOf(
            "io/legado/app/ui/components/dialog/RuleSubEditDialog.kt",
            "io/legado/app/ui/components/dialog/GroupEditDialog.kt",
        )
    }
}
