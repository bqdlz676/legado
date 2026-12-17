package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 月令卡字体槽位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * [io.legado.app.ui.map.globe.astro.ui.YuelingSheet] 内所有族选择一律走
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位单源，组件内不再内联平台
 * Serif / SansSerif 族字面量。本测试以源码文本做负向 + 正向双向守护：
 * ① 源码不再出现内联 FontFamily.Serif / FontFamily.SansSerif 字面量；
 * ② 源码引用 InkFonts 槽位。
 */
class YuelingSheetFamilyGuardTest {

    @Test
    fun `yueling sheet source carries no inline platform family literal`() {
        val source = readSource(relativePath)
        assertTrue("月令卡不得内联 FontFamily.Serif 字面量", !source.contains("FontFamily.Serif"))
        assertTrue("月令卡不得内联 FontFamily.SansSerif 字面量", !source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `yueling sheet source resolves family through InkFonts slots`() {
        val source = readSource(relativePath)
        assertTrue("月令卡族选择必须走 InkFonts 槽位单源", source.contains("InkFonts."))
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
        const val relativePath =
            "io/legado/app/ui/map/globe/astro/ui/YuelingSheet.kt"
    }
}
