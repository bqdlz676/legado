package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-125 守卫：HeaderFooterPanel.kt 的裸字体族必须收口到 InkFonts 槽位。
 *
 * 纯 JVM：仅 junit + java.io.File，不依赖 android.* / Assume / robolectric / mockk。
 * helper 返回 String（file.readText()），不对 File 直接做 .contains；
 * relPath 相对 sourceRoot 书写，不带 app/src/main/java/ 前缀，避免路径翻倍。
 */
class HeaderFooterFamilyGuardTest {

    private val sourceRoot: File by lazy {
        // 兼容本地模块目录（src/main/java）与 CI 仓库根（app/src/main/java，cwd=/home/runner/work/legado/legado）。
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory } ?: File("app/src/main/java")
    }

    private fun readTarget(): String {
        val relPath = "io/legado/app/ui/book/read/headerfooter/HeaderFooterPanel.kt"
        val target = File(sourceRoot, relPath)
        assertTrue("HeaderFooterPanel.kt 不存在: ${target.absolutePath}", target.exists())
        return target.readText()
    }

    @Test
    fun `header footer panel has no bare serif or sans serif family`() {
        val source = readTarget()
        assertFalse("残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun `header footer panel routes through InkFonts`() {
        val source = readTarget()
        assertTrue("未引用 InkFonts 槽位", source.contains("InkFonts."))
    }
}
