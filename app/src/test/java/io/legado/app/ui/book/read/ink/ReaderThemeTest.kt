package io.legado.app.ui.book.read.ink

import io.legado.app.ui.components.ComponentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 ② 五套主题单测：古今通用；纸白/护眼/烛光留烛光暗角，暗色/纯黑关烛光暗角；
 * 纯黑底 #000000 + 高对比白正文为明文口径，其余色板待颜色单源回填。
 */
class ReaderThemeTest {

    @Test
    fun `四套主题齐全且标签与清单行同名`() {
        assertEquals(5, ReaderTheme.entries.size)
        assertEquals("纸白", ReaderTheme.PAPER_WHITE.label)
        assertEquals("护眼", ReaderTheme.EYE_CARE.label)
        assertEquals("暗色", ReaderTheme.DARK.label)
        assertEquals("纯黑", ReaderTheme.PURE_BLACK.label)
        assertEquals("烛光", ReaderTheme.CANDLELIGHT.label)
    }

    @Test
    fun `纸白护眼留烛光暗角暗色纯黑关闭`() {
        assertTrue(ReaderTheme.PAPER_WHITE.showCandlelight)
        assertTrue(ReaderTheme.PAPER_WHITE.showVignette)
        assertTrue(ReaderTheme.EYE_CARE.showCandlelight)
        assertTrue(ReaderTheme.EYE_CARE.showVignette)
        assertTrue(ReaderTheme.CANDLELIGHT.showCandlelight)
        assertTrue(ReaderTheme.CANDLELIGHT.showVignette)

        assertFalse(ReaderTheme.DARK.showCandlelight)
        assertFalse(ReaderTheme.DARK.showVignette)
        assertFalse(ReaderTheme.PURE_BLACK.showCandlelight)
        assertFalse(ReaderTheme.PURE_BLACK.showVignette)
    }

    @Test
    fun `纯黑底白正文纸白取颜色单源色板`() {
        assertEquals(0xFF000000L, ReaderTheme.PURE_BLACK.backgroundArgb)
        assertEquals(0xFFFFFFFFL, ReaderTheme.PURE_BLACK.foregroundArgb)
        assertEquals(ComponentPalette.BG_PAGE, ReaderTheme.PAPER_WHITE.backgroundArgb)
        assertEquals(ComponentPalette.TEXT_PRIMARY, ReaderTheme.PAPER_WHITE.foregroundArgb)
    }

    @Test
    fun `烛光档色板取暖金与墨色 token`() {
        assertEquals(ComponentPalette.BRAND_GOLD, ReaderTheme.CANDLELIGHT.backgroundArgb)
        assertEquals(ComponentPalette.TEXT_PRIMARY, ReaderTheme.CANDLELIGHT.foregroundArgb)
        assertTrue(ReaderTheme.CANDLELIGHT.paperGrain)
    }

    @Test
    fun `护眼暗色色板已按 D23 回填且暗色转发 derive 夜纸`() {
        // 护眼底色为 D23 回填值；DARK 不再手挑夜纸/夜墨，转发 NightPaper.derive 真源。
        // 判定依据（WCAG 2.1，文字与底同被叠层压暗的真实口径）：
        //   护眼 #EBE6D0 × 墨 #1A1410 → 14.56:1（叠最浓暖光后 11.77:1）
        assertEquals(0xFFEBE6D0L, ReaderTheme.EYE_CARE.backgroundArgb)
        assertEquals(ComponentPalette.TEXT_PRIMARY, ReaderTheme.EYE_CARE.foregroundArgb)
        assertEquals(ReaderTheme.nightPalette.paper, ReaderTheme.DARK.backgroundArgb)
        assertEquals(ReaderTheme.nightPalette.ink, ReaderTheme.DARK.foregroundArgb)
    }

    @Test
    fun `暗色纸墨与阅读夜档 derive 逐值一致`() {
        // 唯一真源：derive 夜纸/夜墨同时落到 ReaderTheme.DARK、X63 预设、X81 组件 token，
        // 三处不得分叉；阅读渲染不读本枚举色值，这里只钉预览取色同源。
        val derived = NightPaper.derive(
            ComponentPalette.BG_PAGE,
            ComponentPalette.TEXT_PRIMARY,
            ComponentPalette.BRAND_GOLD,
        )
        assertEquals(derived.paper, ReaderTheme.DARK.backgroundArgb)
        assertEquals(derived.ink, ReaderTheme.DARK.foregroundArgb)
        assertEquals(derived.paper, D20ThemePresets.NIGHT_INK_BLACK.paper)
        assertEquals(derived.ink, D20ThemePresets.NIGHT_INK_BLACK.ink)
    }

    @Test
    fun `五档主题纸面两两不同且暗底配亮墨`() {
        // 基线怪象：五档 backgroundArgb 只有三个不同值、且纸面绘制根本不读它 → 护眼与纸白同色。
        // 回填 + 接线后要求：五档底色两两不同（纸白 / 护眼 / 烛光 三档亮底也互相可辨）。
        val bgs = ReaderTheme.entries.map { it.backgroundArgb }
        assertEquals("五档底色不应有重复值", bgs.size, bgs.toSet().size)
        // 暗底两档必须配亮墨：否则就是白底黑字的反面 —— 黑底黑字。
        listOf(ReaderTheme.DARK, ReaderTheme.PURE_BLACK).forEach { theme ->
            val ink = theme.foregroundArgb ?: 0L
            val avg = ((ink shr 16) and 0xFF) + ((ink shr 8) and 0xFF) + (ink and 0xFF)
            assertTrue("${theme.label} 的墨色应为亮色", avg > 3 * 0x80)
        }
    }

    @Test
    fun `暗色保留颗粒纯黑颗粒反相入口保留`() {
        assertTrue(ReaderTheme.DARK.paperGrain)
        assertTrue(ReaderTheme.PURE_BLACK.paperGrain)
    }

    @Test
    fun `按名取主题未知名回落纸白默认`() {
        assertEquals(ReaderTheme.PAPER_WHITE, ReaderTheme.byLabel("纸白"))
        assertEquals(ReaderTheme.DARK, ReaderTheme.byLabel("暗色"))
        assertEquals(ReaderTheme.CANDLELIGHT, ReaderTheme.byLabel("烛光"))
        assertEquals(ReaderTheme.DEFAULT, ReaderTheme.PAPER_WHITE)
        assertEquals(ReaderTheme.DEFAULT, ReaderTheme.byLabel("不存在主题"))
    }
}
