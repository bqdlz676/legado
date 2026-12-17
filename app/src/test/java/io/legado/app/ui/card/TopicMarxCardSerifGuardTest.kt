package io.legado.app.ui.card

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * TopicMarxCard 字体 token 收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 本卡标题 / 副标题 / 年份族选择一律走 [io.legado.app.ui.book.read.ink.InkFonts] 标题槽位
 * `composeTitleFamily`，组件内不再内联平台 Serif / SansSerif 族字面量。双向守护：
 * ① 主源码不再出现内联 `FontFamily.Serif` / `FontFamily.SansSerif`；
 * ② 主源码引用 InkFonts 槽位取族。
 */
class TopicMarxCardSerifGuardTest {

    @Test
    fun `marx card source carries no inline serif sans family literal`() {
        val source = readSource(SOURCE_RELATIVE)
        val violations = mutableListOf<String>()
        if (source.contains("FontFamily.Serif")) violations.add("内联 FontFamily.Serif")
        if (source.contains("FontFamily.SansSerif")) violations.add("内联 FontFamily.SansSerif")
        assertTrue("TopicMarxCard 不得内联平台族字面量：$violations", violations.isEmpty())
    }

    @Test
    fun `marx card resolves family through InkFonts slot`() {
        val source = readSource(SOURCE_RELATIVE)
        assertTrue("TopicMarxCard 必须引用 InkFonts 字体槽位", source.contains("InkFonts."))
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
        const val SOURCE_RELATIVE = "io/legado/app/ui/card/TopicMarxCard.kt"
    }
}
