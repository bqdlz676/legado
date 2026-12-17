package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 自动任务页字体族收口守卫（纯 JVM 源码断言；仅 org.junit + java.io.File，
 * 不引用平台 / Compose 类型，不使用测试替身框架或条件假设）。
 *
 * SCREEN-SERIF-150：AutoTaskScreen 内裸 FontFamily.Serif / SansSerif 必须收口到
 * InkFonts 三槽（composeFamily / composeSansFamily / composeTitleFamily），
 * 屏内不得再残留裸 Serif / SansSerif 族名。
 */
class AutoTaskFamilyGuardTest {

    private val sourceRoot: File = listOf(
        File("app/src/main/java"),
        File("src/main/java"),
    ).first { it.isDirectory }

    private val screen: String = readSource(REL_PATH)

    @Test
    fun `source file exists under sourceRoot`() {
        assertTrue("目标屏源码必须存在于源码根", sourceRoot.resolve(REL_PATH).isFile)
    }

    @Test
    fun `no bare Serif or SansSerif family remains`() {
        assertFalse("不得残留裸 Serif 族", screen.contains("Serif"))
        assertFalse("不得残留裸 SansSerif 族", screen.contains("SansSerif"))
    }

    @Test
    fun `font family slots delegate to InkFonts`() {
        assertTrue("字体族必须走 InkFonts 槽位", screen.contains("InkFonts."))
    }

    private fun readSource(relPath: String): String {
        return sourceRoot.resolve(relPath).readText()
    }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/autoTask/AutoTaskScreen.kt"
    }
}
