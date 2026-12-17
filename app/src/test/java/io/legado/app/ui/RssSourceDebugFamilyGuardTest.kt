package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * RSS 源调试页字体族收口守卫（纯 JVM：仅 junit + java.io.File，无 android.* / Assume / robolectric / mockk）。
 *
 * 背景：SCREEN-SERIF-143 把页内 8 处裸 FontFamily.SansSerif 收口到 InkFonts.composeSansFamily；
 * 本守卫防止后续改动重新引入裸 Serif / SansSerif，或绕开 InkFonts 槽位直接落系统族。
 *
 * 路径纪律：relPath 相对 sourceRoot 书写（io/legado/app/...），不带 app/src/main/java/ 前缀，
 * 以免测试在 app/ 子目录运行时路径翻倍；helper 一律返回源码字符串（readText），不对 File 直接 .contains。
 */
class RssSourceDebugFamilyGuardTest {

    // sourceRoot 必须声明在所有引用它的属性之前（109 曾因声明在后触发 Variable 'sourceRoot' must be initialized 翻红）。
    private val sourceRoot: File = listOf(
        File("app/src/main/java"),
        File("/home/runner/work/legado/legado/app/src/main/java"),
        File("../app/src/main/java"),
    ).first { it.isDirectory }

    // 相对 sourceRoot 的源码路径；禁止带 app/src/main/java/ 前缀。
    private val sourceRelPath: String =
        "io/legado/app/ui/rss/source/debug/RssSourceDebugScreen.kt"

    private val screenSource: String = readSourceFile(sourceRelPath)

    @Test
    fun `target source file exists under source root`() {
        assertTrue("RSS 源调试页源码必须存在于 sourceRoot 下", File(sourceRoot, sourceRelPath).isFile)
    }

    @Test
    fun `no bare FontFamily Serif remains`() {
        assertFalse(
            "不得残留裸 FontFamily.Serif，标题/正文须走 InkFonts 槽",
            screenSource.contains("FontFamily.Serif"),
        )
    }

    @Test
    fun `no bare FontFamily SansSerif remains`() {
        assertFalse(
            "不得残留裸 FontFamily.SansSerif，须走 InkFonts.composeSansFamily",
            screenSource.contains("FontFamily.SansSerif"),
        )
    }

    @Test
    fun `screen routes through InkFonts slots`() {
        assertTrue("源码必须引用 InkFonts 字体槽", screenSource.contains("InkFonts."))
    }

    private fun readSourceFile(relPath: String): String = File(sourceRoot, relPath).readText()
}
