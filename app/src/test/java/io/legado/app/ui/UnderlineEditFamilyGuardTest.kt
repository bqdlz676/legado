package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-163 裸字体族收口守卫（纯 JVM，仅 org.junit 与 java.io.File，不引 Android / Compose / robolectric / mockk）。
 *
 * 断言口径：
 * - 目标文件在源码树内存在；
 * - 正文不再出现裸 FontFamily.Serif / FontFamily.SansSerif（含不带 FontFamily 前缀的裸族字面量）；
 * - 字体族一律走 InkFonts 三槽（composeFamily / composeTitleFamily / composeSansFamily）。
 *
 * 注意：sourceRoot 必须声明在引用它的 targetFile 之前；helper 以 String 形式回源文，
 * 断言不对 File 对象直接 .contains，避免 CI 下相对路径漂移误判。
 */
class UnderlineEditFamilyGuardTest {

    /** 源码根：兼容仓库根 cwd（app/src/main/java）与 app 模块 cwd（src/main/java）两种 CI 起手目录。 */
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    /** 目标文件相对 sourceRoot 的路径，不带仓库前缀。 */
    private val targetFile: File by lazy {
        File(sourceRoot, targetRelPath)
    }

    private fun readSource(file: File): String = file.readText()

    @Test
    fun `target dialog file exists under source root`() {
        assertTrue("目标文件必须存在：$targetRelPath", targetFile.isFile)
    }

    @Test
    fun `target dialog has no bare serif or sans serif family`() {
        val source = readSource(targetFile)
        assertFalse("不得出现裸 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得出现裸 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertFalse("不得残留裸 Serif 族字面量", source.contains(".Serif"))
        assertFalse("不得残留裸 SansSerif 族字面量", source.contains(".SansSerif"))
    }

    @Test
    fun `target dialog resolves family through InkFonts slots`() {
        val source = readSource(targetFile)
        assertTrue("必须引用 InkFonts 字体族槽位", source.contains("InkFonts."))
    }

    private companion object {
        const val targetRelPath = "io/legado/app/ui/book/read/UnderlineEditDialog.kt"
    }
}
