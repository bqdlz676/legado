package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-203 字体族槽位收口守卫（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 契约：EditSettingsDialog.kt 两处裸字体族已收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 槽位——行标签 16sp Normal Serif 走
 * [InkFonts.composeFamily]，右侧数值 14sp SansSerif 走 [InkFonts.composeSansFamily]；
 * 源码中不得再留 `FontFamily.Serif` / `FontFamily.SansSerif` 裸表达式。
 * `FontFamily.Monospace` 不在本单范围，原样保留（本文件无等宽族引用）。
 *
 * 根解析兼容两种 cwd：本地工程根（`app/src/main/java`）与 CI runner 工作目录
 * （`/home/runner/work/legado/legado`，同样以 `app/src/main/java` 为候选）；裸跑在 app 模块内时
 * 兜底 `src/main/java`。helper 一律返回源码字符串，断言只作用于 String，不直接对 File 调 contains。
 */
class EditSettingsDialogFamilyGuardTest {

    // 先声明根目录，再声明引用它的源码属性；避免属性初始化顺序依赖
    private val sourceRoot: File by lazy {
        sequenceOf(
            File("app/src/main/java"),
            File("/home/runner/work/legado/legado/app/src/main/java"),
            File("src/main/java"),
        ).first { it.isDirectory }
    }

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码文件必须存在: $relative", file.isFile)
        return file.readText()
    }

    private val editSettingsDialog: String
        get() = readSource("io/legado/app/ui/components/dialog/EditSettingsDialog.kt")

    @Test
    fun `dialog routes bare serif and sans families through InkFonts slots`() {
        val source = editSettingsDialog
        assertFalse("不得残留 Serif 裸族表达式", source.contains("Serif"))
        assertFalse("不得残留 SansSerif 裸族表达式", source.contains("SansSerif"))
        assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
    }

    @Test
    fun `referenced InkFonts slot is the contracted compose getter`() {
        val source = editSettingsDialog
        assertTrue(
            "必须引用契约槽位之一（composeFamily / composeSansFamily / composeTitleFamily）",
            source.contains("InkFonts.composeFamily")
                || source.contains("InkFonts.composeSansFamily")
                || source.contains("InkFonts.composeTitleFamily"),
        )
    }
}
