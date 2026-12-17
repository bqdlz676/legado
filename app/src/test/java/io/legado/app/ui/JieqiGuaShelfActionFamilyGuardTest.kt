package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 节气盘 / 卦条 / 书架动作半屏字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * SCREEN-SERIF-89：三处组件内联的平台 Serif 族字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位；本测试以源码文本做双向守护：
 * ① 三文件不再出现裸 `FontFamily.Serif` / `FontFamily.SansSerif`；
 * ② 三文件都引用 `InkFonts.` 槽位。
 *
 * 兼容两种 cwd：CI 仓库根 `/home/runner/work/legado/legado`（源码在 `app/src/main/java`），
 * 或本地模块目录（源码在 `src/main/java`）；relPath 相对 sourceRoot 书写，避免前缀翻倍。
 */
class JieqiGuaShelfActionFamilyGuardTest {

    @Test
    fun `节气盘卦条书架动作半屏字体族收口 InkFonts`() {
        val violations = mutableListOf<String>()
        sources.forEach { relative ->
            val source = readSource(relative)
            if (source.contains("FontFamily.Serif")) violations.add("$relative 残留裸 FontFamily.Serif")
            if (source.contains("FontFamily.SansSerif")) violations.add("$relative 残留裸 FontFamily.SansSerif")
            if (!source.contains("InkFonts.")) violations.add("$relative 未引用 InkFonts 槽位")
        }
        assertTrue("字体族收口违规：$violations", violations.isEmpty())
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
        val sources = listOf(
            "io/legado/app/ui/map/globe/astro/ui/cosmo/JieqiDial.kt",
            "io/legado/app/ui/map/globe/astro/ui/cosmo/GuaStrip.kt",
            "io/legado/app/ui/main/bookshelf/ShelfCardActionSheet.kt",
        )
    }
}
