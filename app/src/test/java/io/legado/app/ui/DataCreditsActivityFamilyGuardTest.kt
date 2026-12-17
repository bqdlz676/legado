package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 出处汇总页字体槽位守卫（SCREEN-SERIF-197）。
 *
 * 主文件不得残留裸 FontFamily.Serif / FontFamily.SansSerif，族路由必须经 InkFonts 槽位；
 * 纯 JVM 单测，只引 junit 与 java.io.File，不依赖 android / robolectric / mockk。
 */
class DataCreditsActivityFamilyGuardTest {

    // sourceRoot 先于引用它的读取 helper 声明；兼容仓库根与模块根两种 CI cwd。
    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }

    // helper 统一返回源文 String，断言只落在 String 上，不直接对 File 做 contains。
    private fun readSource(relPath: String): String =
        File(sourceRoot, relPath).readText()

    @Test
    fun `data credits activity closes bare serif and sans slots`() {
        val relPath = "io/legado/app/ui/credits/DataCreditsActivity.kt"
        val source = readSource(relPath)

        assertTrue("出处页主文件缺失：$relPath", File(sourceRoot, relPath).isFile)
        assertTrue("不得残留裸 FontFamily 标识符", !source.contains("FontFamily"))
        assertTrue("不得残留裸 Serif", !source.contains("Serif"))
        assertTrue("不得残留裸 SansSerif", !source.contains("SansSerif"))
        assertTrue("族路由必须经 InkFonts 槽位", source.contains("InkFonts."))
    }
}
