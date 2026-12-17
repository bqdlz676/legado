package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 导入确认弹窗 / 皮肤选择页族位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SCREEN-SERIF-68：两处壳内不再内联平台 Serif 族字面量，族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位（标题 [InkFonts.composeTitleFamily] /
 * 正文 [InkFonts.composeFamily]）。本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 Serif / SansSerif 族字面量；
 * ② 两文件都引用 InkFonts 槽位。
 *
 * 根解析候选含 `app/src/main/java`，兼容 CI 工作目录（/home/runner/work/legado/legado）与本地仓库根。
 */
class ImportDataSkinPickerFamilyGuardTest {

    @Test
    fun `dialog and skin picker carry no inline serif or sans serif literal`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留 FontFamily.SansSerif")
        }
        assertTrue("壳内不得内联 Serif / SansSerif 族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `dialog and skin picker resolve family through InkFonts slots`() {
        val violations = mutableListOf<String>()
        guardedSources.forEach { relative ->
            val source = readSource(relative)
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("族选择必须走 InkFonts 槽位：$violations", violations.isEmpty())
    }

    /** 读源码为字符串；断言作用于 String，不对 java.io.File 直接调 contains。 */
    private fun readSource(relative: String): String {
        val file = sourceRoot.resolve(relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private companion object {
        val guardedSources = listOf(
            "io/legado/app/ui/association/ImportDataDialog.kt",
            "io/legado/app/ui2/skin/compose/SkinPickerScreen.kt",
        )
    }
}
