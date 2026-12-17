package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 所有书签屏字体族守卫（纯 JVM，仅 junit + java.io.File；无 Android 框架依赖 / Assume / robolectric / mockk）。
 *
 * 断言纪律：屏内不得残留裸 FontFamily.Serif / FontFamily.SansSerif，全部收口到
 * io.legado.app.ui.book.read.ink.InkFonts 的标题 / 正文 / 无衬线三槽。helper 返回 String
 * （readText()），不对 File 直接调用 contains；relPath 相对源码根书写，不带 app/src/main/java 前缀。
 */
class AllBookmarkFamilyGuardTest {

    private companion object {
        const val REL_PATH = "io/legado/app/ui/book/bookmark/AllBookmarkScreen.kt"
    }

    private fun readSource(): String {
        val roots = listOf(
            File("app/src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
            File("../app/src/main/java"),
        )
        val root = roots.firstOrNull { it.isDirectory }
            ?: throw AssertionError("找不到源码根目录，候选：app/src/main/java 等")
        val file = File(root, REL_PATH)
        assertTrue("目标文件存在：${file.absolutePath}", file.exists())
        return file.readText()
    }

    @Test
    fun `bare serif and sansserif families are closed to InkFonts slots`() {
        val source = readSource()
        assertFalse("不得残留裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertTrue("必须收口到 InkFonts 槽位", source.contains("InkFonts."))
    }
}
