package io.legado.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 批注 SVG 模板网格 / 阅读样式面板字体族收口护栏（纯 JVM 源码静态单测，不依赖 Android / Compose 运行时）。
 *
 * 背景：两屏内联的平台无衬线族字面量 [FontFamily.SansSerif] 一律收口到
 * [io.legado.app.ui.book.read.ink.InkFonts] 门面槽位；本测试以源码文本做负向 + 正向双向守护：
 * ① 两文件不再出现内联 Serif / SansSerif 族字面量；
 * ② 两文件都引用 InkFonts，并经 composeSansFamily 取无衬线槽（chip / 标签 / 辅助小字角色）。
 *
 * 解析口径：候选根目录依次为仓库根下 `app/src/main/java` 与模块根下 `src/main/java`，
 * 兼容 CI cwd（/home/runner/work/legado/legado）与本地模块内运行两种工作目录；
 * helper 只回源码字符串（readText()），断言一律作用于字符串，不对 File 直接调 contains。
 */
class ReviewSvgReadStyleFamilyGuardTest {

    @Test
    fun `review svg template grid routes family through InkFonts sans slot`() {
        val source = readSource(GRID_RELATIVE)
        // 负向：不得残留内联 Serif / SansSerif 族字面量（Monospace 等其他族不在本单禁止范围）。
        assertFalse("模板网格不得内联 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("模板网格不得内联 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        // 正向：必须走 InkFonts 无衬线槽，并保留门面 import。
        assertTrue("模板网格必须引用 InkFonts", source.contains("InkFonts."))
        assertTrue("模板网格 chip / 名称标签必须走 composeSansFamily", source.contains("InkFonts.composeSansFamily"))
        assertTrue(
            "模板网格必须 import io.legado.app.ui.book.read.ink.InkFonts",
            source.contains("import io.legado.app.ui.book.read.ink.InkFonts"),
        )
        assertFalse(
            "模板网格已无 FontFamily 引用，应删除 androidx.compose.ui.text.font.FontFamily import",
            source.contains("import androidx.compose.ui.text.font.FontFamily"),
        )
    }

    @Test
    fun `read style panel routes family through InkFonts sans slot`() {
        val source = readSource(PANEL_RELATIVE)
        // 负向：不得残留内联 Serif / SansSerif 族字面量。
        assertFalse("样式面板不得内联 FontFamily.Serif", source.contains("FontFamily.Serif"))
        assertFalse("样式面板不得内联 FontFamily.SansSerif", source.contains("FontFamily.SansSerif"))
        // 正向：必须走 InkFonts 无衬线槽，并保留门面 import。
        assertTrue("样式面板必须引用 InkFonts", source.contains("InkFonts."))
        assertTrue("样式面板工具条 / 预设 chip 必须走 composeSansFamily", source.contains("InkFonts.composeSansFamily"))
        assertTrue(
            "样式面板必须 import io.legado.app.ui.book.read.ink.InkFonts",
            source.contains("import io.legado.app.ui.book.read.ink.InkFonts"),
        )
        assertFalse(
            "样式面板已无 FontFamily 引用，应删除 androidx.compose.ui.text.font.FontFamily import",
            source.contains("import androidx.compose.ui.text.font.FontFamily"),
        )
    }

    private fun readSource(relative: String): String {
        val candidates = listOf(
            File("app/src/main/java/$relative"),
            File("src/main/java/$relative"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("源码缺失（cwd=${System.getProperty("user.dir")}）：$relative", file != null)
        return file!!.readText()
    }

    private companion object {
        const val GRID_RELATIVE = "io/legado/app/ui/book/read/config/ReviewSvgTemplateGrid.kt"
        const val PANEL_RELATIVE = "io/legado/app/ui/book/read/config/ReadStylePanel.kt"
    }
}
