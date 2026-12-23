package io.legado.app.ui2.reading

import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.vertical.VerticalTokens
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.VerticalReaderParams
import io.legado.app.ui.components.computeVerticalColumnMetrics
import io.legado.app.ui.font.FontRole
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 阅读页竖排视觉参数防回归守卫（普通 JVM 单测，只用 JUnit 与 Kotlin stdlib；
 * 被测对象中 [InkTokens] 为 Compose 薄封装，与既有 InkTokensTest 同口径，不在本测试内构造 View / Context）。
 *
 * 口径：每一条断言左侧为实现常量（单源 token），右侧规格值在断言行末注释标注原文出处
 * （切片名:行号 + 原句摘录）。规格未写的参数不立断言；偏差与缺实现条目见交付报告。
 *
 * 规格锚点：
 *  - docs/落文-规格切片/切片-09-阅读页竖排.md:7（3.1~3.3 逐字原文）
 *  - docs/落文-规格切片/切片-09-阅读页竖排.md:12（总纲复核：18sp / 1.8x / 2.5x）
 *  - docs/落文-规格切片/切片-03-设计token与四层框架.md:101-102、:225、:259
 *  - docs/落文-规格切片/切片-14-字体系统.md:7
 *  - docs/落文-规格切片/切片-15-全局动效铁律.md:7
 */
class VerticalLayoutGuardTest {

    private val delta = 1e-9

    // ── §3.1 版心 / 字号 / 行距 / 列距（VerticalReaderParams 单源） ──────────────

    @Test
    fun `版心宽度比例 0点82 与左侧注音栏 18pct`() {
        assertEquals(0.82, VerticalReaderParams.COLUMN_WIDTH_RATIO, delta) // 切片-09:7「列宽 = 屏幕宽 × 0.82」
        assertEquals(0.18f, VerticalTokens.NOTE_BAND_RATIO, 1e-6f) // 切片-09:7「左侧 18% 留给注音/批注小字」
        // 注音栏比例必须由版心比例派生，不允许出现第三套系数。
        assertEquals(1.0 - VerticalReaderParams.COLUMN_WIDTH_RATIO, VerticalTokens.NOTE_BAND_RATIO.toDouble(), 1e-6) // float 常量转 double 有 1e-9 级误差，容差放到 1e-6
    }

    @Test
    fun `正文与注音字号对齐规格`() {
        assertEquals(18.0, VerticalReaderParams.BODY_FONT_SIZE_SP, delta) // 切片-09:7「字号：18sp」；切片-09:12「竖排正文 18sp」
        assertEquals(10.0, VerticalReaderParams.ANNOTATION_FONT_SIZE_SP, delta) // 切片-09:7「注音小字无衬线 10sp」；切片-14:7「注音小字 Noto Sans SC Light 10sp」
    }

    @Test
    fun `行距系数 1点8 列间距系数 2点5`() {
        assertEquals(1.8, VerticalReaderParams.LINE_HEIGHT_RATIO, delta) // 切片-09:7「行距 = 字号 × 1.8」；切片-09:12「行距 1.8x」
        assertEquals(2.5, VerticalReaderParams.COLUMN_GAP_RATIO, delta) // 切片-09:7「列间距 = 字号 × 2.5」；切片-09:12「列间距 2.5x」
    }

    @Test
    fun `章节标题增量 2sp 与标题正文间距 24dp`() {
        assertEquals(2.0, VerticalReaderParams.TITLE_FONT_SIZE_DELTA_SP, delta) // 切片-09:7「比正文大 2sp 加粗」
        assertEquals(24.0, VerticalReaderParams.TITLE_BODY_GAP_DP, delta) // 切片-09:7「与正文间距 24dp」
    }

    @Test
    fun `右缘进度线宽 1dp 且已读段取朱砂单源`() {
        assertEquals(1.0, VerticalReaderParams.PROGRESS_LINE_WIDTH_DP, delta) // 切片-09:7「一条竖线 1dp 宽」
        assertEquals(ComponentPalette.TEXT_ACCENT, VerticalReaderParams.progressLineColor) // 切片-09:7「已读 = 朱砂色」
    }

    // ── §3.2 纸面底色 / 进度线未读色（ComponentPalette 纯数值调色板） ──────────

    @Test
    fun `宣纸底色与云灰未读段对齐规格色值`() {
        assertEquals(0xFFF7F1E6L, ComponentPalette.BG_PAGE) // 切片-09:7「纸张底 #F7F1E6」；切片-03:259「--bg-page: #F7F1E6」
        assertEquals(0xFF9B9687L, ComponentPalette.TEXT_TERTIARY) // 切片-09:7「未读 = 云灰色」
        assertEquals(0xFFC23B2EL, ComponentPalette.TEXT_ACCENT) // 切片-09:7「已读 = 朱砂色」
    }

    @Test
    fun `宣纸噪点颗粒粒度 2px 级`() {
        assertEquals(2f, InkTokens.NOISE_GRID_DP, 1e-6f) // 切片-09:7「叠加 2px noise texture 宣纸颗粒」；切片-03:101「noise texture 宣纸颗粒全覆盖」
    }

    @Test
    fun `烛光暖光色温锚定 2800K`() {
        assertEquals(2800, CandlelightParams.CANDLE_KELVIN) // 切片-09:7「左上角暖光渐变（模拟烛光 2800K）」；切片-03:101「gradient mesh 左上暖光渐变（烛光 2800K）」
    }

    // ── §3.3 翻页掀角：时长 / 背面透印 alpha / 缓动曲线 ────────────────────────

    @Test
    fun `掀角翻页时长 400ms 背面墨透 15pct`() {
        assertEquals(400, VerticalTokens.PAGE_PEEK_DURATION_MS) // 切片-09:7「整页像真实纸张翻过去（400ms）」；切片-03:102「掀角 400ms」；切片-15:7「翻页掀角400ms」
        assertEquals(0.15f, VerticalTokens.BACK_INK_ALPHA, 1e-6f) // 切片-09:7「texture alpha 15%」；切片-03:102「背面墨透 15%」
    }

    @Test
    fun `掀角缓动曲线 cubic-bezier 0点4 0 0点2 1`() {
        assertArrayEquals(
            floatArrayOf(0.4f, 0f, 0.2f, 1f), // 切片-15:7「翻页掀角400ms cubic-bezier(0.4,0,0.2,1)」
            ComponentPalette.PAGE_TURN_EASING,
            1e-6f,
        )
    }

    // ── §3.1 / 切片-14 字体角色契约（FontRole 枚举，纯 JVM） ───────────────────

    @Test
    fun `正文宋体 注音无衬线 Light 标题 SemiBold 候选就位`() {
        assertTrue(
            FontRole.BODY_SERIF.candidateAssets.any { it.startsWith("NotoSerifSC-Regular") }, // 切片-09:7「正文 Noto Serif SC（思源宋体）」；切片-14:7「正文（宋体）Noto Serif SC」
        )
        assertTrue(
            FontRole.LABEL_SANS.candidateAssets.any { it.startsWith("NotoSansSC-Light") }, // 切片-03:225「注音小字 Noto Sans SC Light 10sp」；切片-14:7「注音小字 Noto Sans SC Light 10sp」
        )
        assertEquals(10, FontRole.LABEL_SANS.sizeSp!!) // 切片-09:7「注音小字无衬线 10sp」
        assertTrue(
            FontRole.TITLE_SERIF.candidateAssets.any { it.startsWith("NotoSerifSC-SemiBold") }, // 切片-09:7「加粗」；切片-14:7「标题思源宋体 SemiBold」
        )
    }

    // ── 派生度量：屏宽 1080dp / 字号 18sp 时的栏宽 · 行高 · 列间距 ─────────────

    @Test
    fun `派生度量 1080dp 栏宽 885点6 行高 32点4 列间距 45`() {
        val metrics = computeVerticalColumnMetrics(screenWidthDp = 1080.0, fontSizeSp = 18.0)
        assertEquals(885.6, metrics.columnWidthDp, delta) // 1080 × 0.82（切片-09:7 列宽比例）
        assertEquals(32.4, metrics.lineHeightSp, delta) // 18 × 1.8（切片-09:7 行距系数）
        assertEquals(45.0, metrics.columnGapSp, delta) // 18 × 2.5（切片-09:7 列间距系数）
    }
}
