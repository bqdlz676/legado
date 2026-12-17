package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 守卫：CalendarPlate 的裸字体族已收口到 InkFonts 槽位。
 *
 * 纯 JVM 测试：仅 junit + java.io.File，不引 android、不引 Compose、不使用 Assume。
 * 根解析候选须含 `app/src/main/java`，兼容本地 cwd 仓库根与 CI cwd。
 */
class CalendarPlateFamilyGuardTest {

    // sourceRoot 必须先于引用它的 source 属性声明（字段按声明顺序初始化）。
    private val sourceRoot: File = sequenceOf(File("src/main/java"), File("app/src/main/java"))
        .first { it.isDirectory }
    private val relPath = "io/legado/app/ui/map/globe/astro/ui/cosmo/CalendarPlate.kt"
    private val source = sourceOf(relPath)

    @Test
    fun `calendar plate source resolves under a source root`() {
        assertTrue("历法牌源码必须能在源码根解析到", source.isNotEmpty())
    }

    @Test
    fun `bare serif and sans families are routed to InkFonts slots`() {
        assertFalse("不得残留 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("不得残留 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        assertTrue("字体族必须收口到 InkFonts 槽位", source.contains("InkFonts."))
    }

    @Test
    fun `residual bare FontFamily import is removed`() {
        // 收口后全文不再引用 FontFamily 类型，旧 import 必须已删，避免未用 import 告警。
        assertFalse(
            "收口后不得残留 import androidx.compose.ui.text.font.FontFamily",
            source.contains("import androidx.compose.ui.text.font.FontFamily"),
        )
    }

    private fun sourceOf(relativePath: String): String {
        val file = File(sourceRoot, relativePath)
        assertTrue("missing source file: $relativePath", file.isFile)
        return file.readText()
    }
}
