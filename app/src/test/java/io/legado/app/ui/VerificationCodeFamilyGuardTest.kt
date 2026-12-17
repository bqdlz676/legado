package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 验证码对话框字体族收口守卫（纯 JVM 源码静态单测，仅 junit + java.io.File，
 * 不依赖 android / Assume / robolectric / mockk）。
 *
 * 收口口径：裸 FontFamily.Serif/SansSerif 一律回 InkFonts 三槽；本屏四处 Normal
 * 正文 / 说明 / 标签 / 输入框正文归 composeFamily。本测试双向守护：
 * ① 源码不再出现裸 Serif / SansSerif 族字面量与 FontFamily 残留引用；
 * ② 源码经 InkFonts 取族并补对应 import。
 */
class VerificationCodeFamilyGuardTest {

    // sourceRoot 必须声明在引用它的属性之前：先定根，再给相对路径与源码句柄。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    // relPath 相对 sourceRoot 不带 app/ 或 src/main/java 前缀。
    private val relPath = "io/legado/app/ui/association/VerificationCodeDialog.kt"

    private val dialogSource: String by lazy { readSource(relPath) }

    @Test
    fun `verification dialog source exists under source root`() {
        assertTrue("验证码对话框源码必须存在：$relPath", File(sourceRoot, relPath).isFile)
    }

    @Test
    fun `no bare Serif or SansSerif family literal remains`() {
        assertFalse("不得残留裸 FontFamily.Serif", dialogSource.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", dialogSource.contains("FontFamily.SansSerif"))
        assertFalse("不得残留裸 Serif 族字面量", dialogSource.contains("Serif"))
        assertFalse("不得残留裸 SansSerif 族字面量", dialogSource.contains("SansSerif"))
        assertFalse("收口后不得再出现 FontFamily 引用", dialogSource.contains("FontFamily"))
    }

    @Test
    fun `family slots route through InkFonts`() {
        assertTrue("必须引用 InkFonts 取族", dialogSource.contains("InkFonts."))
        assertTrue(
            "必须导入 io.legado.app.ui.book.read.ink.InkFonts",
            dialogSource.contains("import io.legado.app.ui.book.read.ink.InkFonts"),
        )
    }

    // helper 返回 String；断言一律打在返回的文本上，不对 File 直接 .contains。
    private fun readSource(relative: String): String {
        val file = File(sourceRoot, relative)
        assertTrue("源码缺失：$relative", file.isFile)
        return file.readText()
    }
}
