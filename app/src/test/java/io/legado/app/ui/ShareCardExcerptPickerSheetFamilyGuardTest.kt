package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-182 字体族槽位收口守卫（纯 JVM 静态源码断言，不依赖 Android / Compose 运行时）。
 *
 * 契约：ShareCardExcerptPickerSheet.kt 三处裸 `FontFamily.Serif` 已收口到
 * `io.legado.app.ui.book.read.ink.InkFonts` 的 composeFamily 槽位；源码中不得再留
 * `FontFamily.Serif` / `FontFamily.SansSerif` 裸表达式；本单无 SansSerif / Monospace 引用。
 *
 * 根解析兼容两种 cwd：本地工程根（`app/src/main/java`）与 CI runner 工作目录
 * （同样以 `app/src/main/java` 为候选）；裸跑在 app 模块内时兜底 `src/main/java`。
 * helper 一律返回源码字符串，断言只作用于 String，不直接对 File 调 contains。
 */
class ShareCardExcerptPickerSheetFamilyGuardTest {

    // sourceRoot 先于引用它的 readSource / 源码属性声明；候选兼容 CI 仓库根与模块内 cwd。
    private val sourceRoot: File by lazy {
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }
    }

    private val relPath: String =
        "io/legado/app/ui/book/read/sharecard/ShareCardExcerptPickerSheet.kt"

    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码文件必须存在: $relative", file.isFile)
        return file.readText()
    }

    private val excerptPicker: String
        get() = readSource(relPath)

    @Test
    fun `bare serif and sans families route through InkFonts slots`() {
        assertFalse("不得残留 FontFamily.Serif 裸表达式", excerptPicker.contains("FontFamily.Serif"))
        assertFalse("不得残留 FontFamily.SansSerif 裸表达式", excerptPicker.contains("FontFamily.SansSerif"))
        assertTrue("必须引用 InkFonts 槽位", excerptPicker.contains("InkFonts."))
    }

    @Test
    fun `referenced InkFonts slot is the contracted compose getter`() {
        assertTrue(
            "必须引用契约槽位之一（composeTitleFamily / composeFamily / composeSansFamily）",
            excerptPicker.contains("InkFonts.composeTitleFamily")
                || excerptPicker.contains("InkFonts.composeFamily")
                || excerptPicker.contains("InkFonts.composeSansFamily"),
        )
    }
}
