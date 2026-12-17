package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CategoryCard 字体族收口守卫（纯 JVM，不起 Application / Compose 宿主，仅 junit + java.io.File）。
 *
 * 闸：主文件只走 InkFonts 三槽，不残留裸 FontFamily.Serif / SansSerif；
 * sourceRoot 候选兼容 CI 以仓根或 app 模块根为工作目录两种情形。
 */
class CategoryCardFamilyGuardTest {

    // sourceRoot 先声明，再被下方 source() 引用；候选含 app/src/main/java，relPath 不带模块前缀。
    private val sourceRoot: File = listOf(
        File("app/src/main/java"),
        File("src/main/java"),
    ).firstOrNull { it.isDirectory } ?: error("Missing app/src/main/java source root")

    private val relPath = "io/legado/app/ui/card/CategoryCard.kt"

    private fun source(): String {
        val file = File(sourceRoot, relPath)
        assertTrue("CategoryCard.kt 须存在：$relPath", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun `主文件收口 InkFonts 槽位无裸族`() {
        val src = source()
        assertTrue("须引用 InkFonts 槽位", src.contains("InkFonts."))
        assertFalse("不得残留裸 FontFamily.Serif", src.contains("FontFamily.Serif"))
        assertFalse("不得残留裸 FontFamily.SansSerif", src.contains("FontFamily.SansSerif"))
        assertFalse("不得残留裸 SansSerif 字样", src.contains("SansSerif"))
        assertFalse("不得残留裸 Serif 字样", src.contains("Serif"))
    }
}
