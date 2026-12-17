package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 法典（器谱二级页）字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * InkCodexScreen.kt 内裸 [androidx.compose.ui.text.font.FontFamily] 字面量一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 槽位：标题 / 大标题走 composeTitleFamily，
 * 正文 / 说明 / 副标题 / 标签 / chip / 小字 / 导航符号走 composeFamily；
 * 本测试做双向守护：① 源码不再出现内联 Serif / SansSerif 族字面量；② 源码引用 InkFonts。
 */
class InkCodexFamilyGuardTest {

    @Test
    fun `codex screen carries no inline serif or sans-serif family literal`() {
        val source = readSource(sourceRelative)
        assertTrue(
            "法典页不得内联 FontFamily.Serif 族字面量",
            !source.contains("FontFamily.Serif"),
        )
        assertTrue(
            "法典页不得内联 FontFamily.SansSerif 族字面量",
            !source.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `codex screen resolves family through InkFonts`() {
        val source = readSource(sourceRelative)
        assertTrue(
            "法典页字体族必须经 InkFonts 槽位取族",
            source.contains("InkFonts."),
        )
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
        const val sourceRelative = "io/legado/app/ui/codex/InkCodexScreen.kt"
    }
}
