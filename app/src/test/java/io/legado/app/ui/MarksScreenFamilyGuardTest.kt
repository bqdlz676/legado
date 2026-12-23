package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书摘屏字体族收口守卫（SCREEN-SERIF-123）。
 *
 * 纯 JVM 源码断言：不依赖 Android / Compose 运行时；读 MarksScreen.kt 文本，
 * 钉住裸 FontFamily.Serif / FontFamily.SansSerif 全部收口到 InkFonts 槽位，
 * 防回退系统裸族。字号 / 字重 / 行高 / 颜色 / 文案 / 逻辑不在本守卫内。
 */
class MarksScreenFamilyGuardTest {

    @Test
    fun `书摘屏裸族全部收口 InkFonts 槽位`() {
        val file = File(sourceRoot(), REL_PATH)
        assertTrue("目标文件必须存在：$REL_PATH", file.isFile)

        val source = readSource()
        assertFalse("不得残留 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得残留 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertTrue("必须引用 InkFonts 槽位", source.contains("InkFonts."))
    }

    /** 守卫helper：整文件读成 String 返回，断言只作用于 String，不对 File 直接 contains。 */
    private fun readSource(): String = File(sourceRoot(), REL_PATH).readText()

    /**
     * 路径兜底：CI cwd 为仓库根（/home/runner/work/legado/legado）时取 app/src/main/java；
     * 本地以 app 模块为 cwd 时取 src/main/java。relPath 相对 sourceRoot，不带模块前缀。
     */
    private fun sourceRoot(): File =
        sequenceOf(File("app/src/main/java"), File("src/main/java"))
            .first { it.isDirectory }

    private companion object {
        const val REL_PATH = "io/legado/app/ui/main/marks/MarksScreen.kt"
    }
}
