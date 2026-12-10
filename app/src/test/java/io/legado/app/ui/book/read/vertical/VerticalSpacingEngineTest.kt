package io.legado.app.ui.book.read.vertical

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 竖排引擎 —— 行距 / 标题间距 / 序号间距接入后的度量单测。
 *
 * 覆盖：
 * - 配置 Int → 行距倍率换算（口径对齐 ChapterProvider.upStyle）；
 * - 标题序号前缀识别（对齐 ChapterTitleParser）；
 * - pitch 随行距倍率单调、负倍率保底 1 em 不叠压；
 * - 引擎层面松行距每列字数不增（容量随行距单调）。
 *
 * 纯 JVM：字号以 px 注入，不依赖 Android 尺寸换算与 TextPaint。
 */
class VerticalSpacingEngineTest {

    private companion object {
        const val W = 1080
        const val H = 1920
        const val BODY_PX = 36f
        const val TITLE_PX = 40f
    }

    private fun spec(
        bodyLineMul: Float = 1f,
        titleLineMul: Float = 1f,
    ) = VerticalLayoutSpec.create(
        viewWidthPx = W.toFloat(),
        viewHeightPx = H.toFloat(),
        bodySizePx = BODY_PX,
        titleSizePx = TITLE_PX,
        bodyLineMul = bodyLineMul,
        titleLineMul = titleLineMul,
    )

    // ------------------------------------------------------------- 倍率换算

    @Test
    fun `body line spacing extra divides by ten to multiplier`() {
        assertEquals(1.2f, VerticalPxResolver.bodyLineMul(12), 1e-6f)
        assertEquals(-1f, VerticalPxResolver.bodyLineMul(-10), 1e-6f)
        assertEquals(4f, VerticalPxResolver.bodyLineMul(40), 1e-6f)
        assertEquals(0f, VerticalPxResolver.bodyLineMul(0), 1e-6f)
    }

    @Test
    fun `title line spacing extra maps to clamped multiplier`() {
        assertEquals(1f, VerticalPxResolver.titleLineMul(0), 1e-6f)
        assertEquals(0.8f, VerticalPxResolver.titleLineMul(-20), 1e-6f)
        assertEquals(1.3f, VerticalPxResolver.titleLineMul(30), 1e-6f)
        // 越界夹紧到 [-20, 30] 区间，与 upStyle 口径一致。
        assertEquals(0.8f, VerticalPxResolver.titleLineMul(-99), 1e-6f)
        assertEquals(1.3f, VerticalPxResolver.titleLineMul(99), 1e-6f)
    }

    // ------------------------------------------------------------- 序号前缀

    @Test
    fun `title number prefix recognized by legacy regex`() {
        assertEquals(3, VerticalTitleNumber.numberCharCount("第一章 城濮之战"))
        assertEquals(3, VerticalTitleNumber.numberCharCount("番外三 旧闻杂录"))
        assertEquals(6, VerticalTitleNumber.numberCharCount("第一百二十章 晋楚交兵"))
        // 无序号前缀：不插序号间距。
        assertEquals(0, VerticalTitleNumber.numberCharCount("城濮之战"))
        assertEquals(0, VerticalTitleNumber.numberCharCount(""))
    }

    // ------------------------------------------------------------- 规格 pitch

    @Test
    fun `body pitch grows with multiplier and rows stay monotone`() {
        val base = spec()
        val loose = spec(bodyLineMul = 2f)

        assertTrue(loose.bodyPitchPx > base.bodyPitchPx)
        // 容量口径统一到 canFit：用版心高除以 pitch 推算可容行数，松行距不得多于紧行距
        val baseRows = (base.contentHeight / base.bodyPitchPx).toInt()
        val looseRows = (loose.contentHeight / loose.bodyPitchPx).toInt()
        assertTrue("松行距每列字数不得多于紧行距", looseRows <= baseRows)
    }

    @Test
    fun `negative multiplier floors at one em without glyph overlap`() {
        val tight = spec(bodyLineMul = -1f)

        assertTrue(tight.bodyPitchPx >= BODY_PX)
        assertTrue(tight.contentHeight / tight.bodyPitchPx >= 1f)
    }

    @Test
    fun `title pitch grows with title multiplier`() {
        val base = spec(titleLineMul = 1f)
        val loose = spec(titleLineMul = 1.3f)

        assertTrue(loose.titlePitchPx > base.titlePitchPx)
        assertTrue(loose.titlePitchPx >= TITLE_PX)
    }

    // ------------------------------------------------------------- 引擎端到端

    @Test
    fun `loose body spacing yields no more chars per first column`() {
        val tight = VerticalLayoutEngine(
            bodySizePx = BODY_PX,
            titleSizePx = TITLE_PX,
            metrics = DefaultTypefaceMetrics(),
            bodyLineMul = 1f,
        )
        val loose = VerticalLayoutEngine(
            bodySizePx = BODY_PX,
            titleSizePx = TITLE_PX,
            metrics = DefaultTypefaceMetrics(),
            bodyLineMul = 2f,
        )
        val text = "城濮之战晋师败楚".repeat(40)

        val tightPage = tight.layout(text, W, H)
        val loosePage = loose.layout(text, W, H)

        val tightFirstCol = tightPage.columns.firstOrNull()?.cells?.size ?: 0
        val looseFirstCol = loosePage.columns.firstOrNull()?.cells?.size ?: 0
        assertTrue(looseFirstCol > 0)
        assertTrue("松行距首列字数不得多于紧行距", looseFirstCol <= tightFirstCol)
    }

    @Test
    fun `different multiplier lays second cell at different baseline`() {
        val tight = VerticalLayoutEngine(
            bodySizePx = BODY_PX,
            titleSizePx = TITLE_PX,
            metrics = DefaultTypefaceMetrics(),
            bodyLineMul = 1f,
        )
        val loose = VerticalLayoutEngine(
            bodySizePx = BODY_PX,
            titleSizePx = TITLE_PX,
            metrics = DefaultTypefaceMetrics(),
            bodyLineMul = 2f,
        )
        val text = "城濮之战晋师败楚".repeat(20)

        val tightPage = tight.layout(text, W, H)
        val loosePage = loose.layout(text, W, H)

        val tightSecond = tightPage.columns.first().cells[1]
        val looseSecond = loosePage.columns.first().cells[1]
        // 首字都在版心顶；第二字基线随行距倍率拉开，证明 pitch 真正参与了度量。
        assertTrue(looseSecond.y > tightSecond.y)
    }
}
