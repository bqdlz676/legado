package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SCREEN-SERIF-200 屏幕裸字体族收口守卫（纯 JVM：仅 org.junit + java.io.File，
 * 不引平台运行时、不引测试替身框架）。
 *
 * 规格：components/InkToast.kt 内裸 FontFamily.Serif / SansSerif 必须收口到
 * InkFonts 三槽（composeTitleFamily / composeFamily / composeSansFamily）；
 * 本测试静态校验：主文件存在、不再出现裸 Serif / SansSerif、且已引用 InkFonts 槽位。
 */
class InkToastFamilyGuardTest {

    /** 仓库根候选：本地开发 cwd 可能在 app/ 下（src/main/java），CI cwd 在仓库根（app/src/main/java）。 */
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    /** 目标主文件，相对 [sourceRoot]，不带 io/legado 前缀由 relPath 自带。 */
    private val targetFile: File by lazy {
        File(sourceRoot, relPath)
    }

    /** 源码文本助手：返回 String，断言在字符串上做 contains，不对 File 直接 .contains。 */
    private fun sourceText(): String = targetFile.readText()

    private companion object {
        const val relPath = "io/legado/app/ui/components/InkToast.kt"
    }

    @Test
    fun `ink toast source file exists under source root`() {
        assertTrue("主文件不存在：$relPath", targetFile.isFile)
    }

    @Test
    fun `no bare Serif family remains in ink toast source`() {
        val source = sourceText()
        assertFalse("主文件不得再出现裸 Serif 族", source.contains("Serif"))
    }

    @Test
    fun `no bare SansSerif family remains in ink toast source`() {
        val source = sourceText()
        assertFalse("主文件不得再出现裸 SansSerif 族", source.contains("SansSerif"))
    }

    @Test
    fun `ink toast source references InkFonts compose family slot`() {
        val source = sourceText()
        assertTrue("主文件必须引用 InkFonts 槽位", source.contains("InkFonts."))
    }
}
