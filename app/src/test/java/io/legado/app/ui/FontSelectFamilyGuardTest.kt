package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字体选择面板族位收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * FontSelectPanel.kt 内不再内联平台 Serif / SansSerif 族字面量，全部经
 * [io.legado.app.ui.book.read.ink.InkFonts] 三槽（正文 / 无衬线 / 标题）取族。
 * 本测试以源码文本做负向 + 正向双向守护：
 * ① 源码文件存在；
 * ② 源码不含 Serif / SansSerif 内联字面量；
 * ③ 源码引用 InkFonts。
 */
class FontSelectFamilyGuardTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }

    @Test
    fun `font select panel carries no inline serif or sans literal`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("源码不得内联 Serif 族字面量：$RELATIVE_PATH", !source.contains("Serif"))
        assertTrue("源码不得内联 SansSerif 族字面量：$RELATIVE_PATH", !source.contains("SansSerif"))
    }

    @Test
    fun `font select panel resolves family through InkFonts`() {
        val source = readSource(RELATIVE_PATH)
        assertTrue("源码必须引用 InkFonts：$RELATIVE_PATH", source.contains("InkFonts"))
    }

    private companion object {
        const val RELATIVE_PATH = "io/legado/app/ui/font/FontSelectPanel.kt"
    }
}
