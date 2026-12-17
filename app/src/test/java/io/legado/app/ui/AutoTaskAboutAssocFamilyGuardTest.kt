package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-87 字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 自动任务编辑页、调试宿主、关于页、加书弹窗四个壳组件的族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（composeTitleFamily / composeFamily /
 * composeSansFamily），组件内不再内联平台 Serif / SansSerif 族字面量。本测试以源码文本做
 * 负向 + 正向双向守护：
 * ① 四文件不再出现内联 `FontFamily.Serif` / `FontFamily.SansSerif` 字面量；
 * ② 四文件都引用 InkFonts 槽位取族。
 *
 * 根目录候选兼容两种 CI / 本地 cwd：仓库根（`app/src/main/java`）与 app 模块目录（`src/main/java`）；
 * 相对路径 relPath 一律相对 sourceRoot 书写，避免前缀翻倍。
 */
class AutoTaskAboutAssocFamilyGuardTest {

    @Test
    fun `target shells carry no inline serif or sans-serif family literal`() {
        val violations = mutableListOf<String>()
        targetSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("四壳组件不得内联 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `target shells resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        targetSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("四壳组件族选择必须走 InkFonts 单源：$violations", violations.isEmpty())
    }

    /** 读取源码文本；返回 String，不在 File 句柄上直接调用 contains（SCREEN-57 口径）。 */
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
        val targetSources = listOf(
            "io/legado/app/ui/autoTask/AutoTaskEditScreen.kt",
            "io/legado/app/ui/autoTask/AutoTaskDebugActivity.kt",
            "io/legado/app/ui/about/AboutInkActivity.kt",
            "io/legado/app/ui/association/AddToBookshelfDialog.kt",
        )
    }
}
