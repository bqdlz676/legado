package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * InkCard / CustomGroupDialog 字体族槽位守卫（纯 JVM 静态单测，不依赖 Android / Compose 运行时）。
 *
 * 契约：两个公共组件内不得再出现裸 FontFamily.Serif / SansSerif；字体族必须收口到
 * io.legado.app.ui.book.read.ink.InkFonts 的 composeTitleFamily / composeFamily /
 * composeSansFamily 槽位。断言全部作用于源码字符串，helper 只回 readText()，
 * 不对 java.io.File 直接调 contains。
 */
class InkCardDialogFamilyGuardTest {

    private companion object {
        const val INK_CARD = "app/src/main/java/io/legado/app/ui/components/InkCard.kt"
        const val CUSTOM_GROUP_DIALOG =
            "app/src/main/java/io/legado/app/ui/components/dialog/CustomGroupDialog.kt"
    }

    @Test
    fun inkCardFamiliesRouteToInkFontsSlots() {
        val source = source(INK_CARD)
        assertTrue("InkCard 必须引用 InkFonts 槽位", source.contains("InkFonts."))
        assertTrue(
            "InkCard 必须导入 InkFonts",
            source.contains("import io.legado.app.ui.book.read.ink.InkFonts"),
        )
        assertFalse("InkCard 不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("InkCard 不得残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
    }

    @Test
    fun customGroupDialogFamiliesRouteToInkFontsSlots() {
        val source = source(CUSTOM_GROUP_DIALOG)
        assertTrue("CustomGroupDialog 必须引用 InkFonts 槽位", source.contains("InkFonts."))
        assertTrue(
            "CustomGroupDialog 必须导入 InkFonts",
            source.contains("import io.legado.app.ui.book.read.ink.InkFonts"),
        )
        assertFalse("CustomGroupDialog 不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse(
            "CustomGroupDialog 不得残留裸 FontFamily.SansSerif",
            source.contains("FontFamily.SansSerif"),
        )
    }

    /**
     * 按候选根解析源码并回字符串；File 仅用于存在性判断与读取，contains 一律作用于返回的源码串。
     * 候选兼容：仓库根直接运行、CI 检出目录 /home/runner/work/legado/legado。
     */
    private fun source(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File(relativePath.removePrefix("app/")),
            File("/home/runner/work/legado/legado/$relativePath"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Missing source file: $relativePath (searched ${candidates.joinToString { it.path }})")
        return file.readText()
    }
}
