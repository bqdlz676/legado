package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 编辑器设置 / 离线缓存区间两弹窗字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 两弹窗内的族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 槽位单源，
 * 组件内不再内联平台 Serif / SansSerif 族字面量。本测试以源码文本做双向守护：
 * ① 两文件不再出现内联 Serif / SansSerif 族字面量，也不残留裸 FontFamily import；
 * ② 两文件都经 InkFonts 槽位取族。
 */
class EditSettingsDownloadChoiceFamilyGuardTest {

    @Test
    fun `two dialog sources carry no inline serif or sans family literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 内联 Serif 族")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 内联 SansSerif 族")
            if (source.contains("import androidx.compose.ui.text.font.FontFamily")) {
                violations.add("$relative 残留裸 FontFamily import")
            }
        }
        assertTrue("弹窗组件不得内联 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `two dialog sources resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未经 InkFonts 槽位取族")
        }
        assertTrue("弹窗组件族选择必须走 InkFonts 槽位单源：$violations", violations.isEmpty())
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        // CI 检出根为 /home/runner/work/legado/legado，故首选 app/src/main/java；本地仓根同口径。
        val root = sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .firstOrNull { it.isDirectory }
        assertTrue("未解析到 main 源码根（兼容 CI cwd /home/runner/work/legado/legado）", root != null)
        root!!
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/components/dialog/EditSettingsDialog.kt",
            "io/legado/app/ui/components/dialog/DownloadChoiceDialog.kt",
        )
    }
}
