package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 主题卡 / 弹窗字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 四个组件的族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 槽位单源，
 * 组件内不再内联平台 Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 四文件均存在，且不再出现内联 `FontFamily.Serif` / `FontFamily.SansSerif` 字面量；
 * ② 四文件都引用 InkFonts 并经其槽位 getter 取族。
 *
 * 注意：`FontFamily.Monospace` 等宽族按规格原样保留，不在本护栏禁列内。
 */
class TopicMarxDialogsFamilyGuardTest {

    @Test
    fun `hero card and dialogs carry no inline serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 内联 Serif 族字面量")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 内联 SansSerif 族字面量")
        }
        assertTrue("组件不得内联平台字体族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `hero card and dialogs resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 字体槽位")
        }
        assertTrue("组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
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
            File("/home/runner/work/legado/legado/app/src/main/java"),
        ).first { it.isDirectory }
    }

    private companion object {
        val sources = listOf(
            "io/legado/app/ui/card/TopicMarxCard.kt",
            "io/legado/app/ui/components/dialog/ClickActionConfigDialog.kt",
            "io/legado/app/ui/components/dialog/EditTextDialog.kt",
            "io/legado/app/ui/components/dialog/SourcePickerDialog.kt",
        )
    }
}
