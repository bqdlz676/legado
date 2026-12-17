package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-158 守卫：BookInfoEditScreen 裸字体族收口到 InkFonts 槽位。
 * 纯 JVM 源码文本断言，不触 Android / Robolectric / MockK。
 */
class BookInfoEditFamilyGuardTest {

    // sourceRoot 先声明：下方 sourceText helper 引用它，属性顺序不可倒置。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    private fun sourceText(relPath: String): String {
        val file = File(sourceRoot, relPath)
        assertTrue("source file missing: $relPath", file.isFile)
        return file.readText()
    }

    @Test
    fun `book info edit screen closes bare font families`() {
        val source = sourceText(
            "io/legado/app/ui/book/info/edit/BookInfoEditScreen.kt"
        )
        assertFalse("bare FontFamily reference remains", source.contains("FontFamily"))
        assertFalse("bare FontFamily.Serif remains", source.contains("FontFamily.Serif"))
        assertFalse("bare FontFamily.SansSerif remains", source.contains("FontFamily.SansSerif"))
        assertFalse("bare Serif family word remains", source.contains("Serif"))
        assertFalse("bare SansSerif family word remains", source.contains("SansSerif"))
        assertTrue("InkFonts family slot not referenced", source.contains("InkFonts."))
    }
}
