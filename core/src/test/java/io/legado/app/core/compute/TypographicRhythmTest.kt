package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [TypographicRhythm] 行距字距自适应单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：基准行距、长行增距、段间距比例、标点 / 西文字距差异化、
 * 竖排列宽随动、短行缩字号、越界夹取、字号 / 行宽 / 字距 / 字数四类拒绝分支、确定性；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class TypographicRhythmTest {

    /** 从任意成功态取度量四值；落 InsufficientData 直接失败，避免空断言兜底。 */
    private fun metricsOf(result: RhythmResult): RhythmMetrics = when (result) {
        is RhythmResult.Rhythmic -> result.metrics
        is RhythmResult.Adjusted -> result.metrics
        is RhythmResult.Clamped -> result.metrics
        is RhythmResult.InsufficientData -> {
            fail("不应落入 InsufficientData：${result.reason}")
            throw IllegalStateException("unreachable")
        }
    }

    @Test
    fun `标准字号行距取基准倍数段间距按比例派生`() {
        // 红点：基准行距 / 段间距比例被改丢，或基准档被误判成调整 / 夹取态，本断言红。
        val result = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙丙丁戊己庚辛壬癸",
        )
        assertTrue(result is RhythmResult.Rhythmic)
        val rhythmic = result as RhythmResult.Rhythmic
        val metrics = rhythmic.metrics
        assertEquals(16f, metrics.fontSizePx, 1e-6f)
        assertEquals(TypographicRhythm.BASE_LINE_HEIGHT_RATIO, metrics.lineHeightRatio, 1e-6f)
        assertEquals(
            TypographicRhythm.BASE_LINE_HEIGHT_RATIO * TypographicRhythm.PARAGRAPH_GAP_TO_LINE_RATIO,
            metrics.paragraphGapRatio,
            1e-6f,
        )
        assertEquals(RhythmOrientation.Horizontal, rhythmic.scale.orientation)
        assertEquals(LineDensity.Standard, rhythmic.scale.density)
        assertEquals(10, rhythmic.scale.charsPerLine)
    }

    @Test
    fun `一行字数多则行距较基准增大避免串行`() {
        // 红点：长行未逐字增距，行距仍取基准，本断言红。
        val text = "甲".repeat(40)
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 40f, lineText = text)
        val metrics = metricsOf(result)
        assertTrue(metrics.lineHeightRatio > TypographicRhythm.BASE_LINE_HEIGHT_RATIO)
        assertTrue(metrics.lineHeightRatio < TypographicRhythm.MAX_LINE_HEIGHT_RATIO)
    }

    @Test
    fun `段间距为行距的固定比例`() {
        // 红点：段间距脱离行距独立成档，或比例系数被改丢，本断言红。
        val text = "甲".repeat(40)
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 40f, lineText = text)
        val metrics = metricsOf(result)
        assertEquals(
            metrics.lineHeightRatio * TypographicRhythm.PARAGRAPH_GAP_TO_LINE_RATIO,
            metrics.paragraphGapRatio,
            1e-6f,
        )
    }

    @Test
    fun `行内标点字距相对纯汉字收紧`() {
        // 红点：标点收紧档未生效，或收紧量方向写反，本断言红。
        val punctResult = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙丙丁，戊己庚辛",
            baseLetterSpacingCells = 0.04f,
        )
        val plainResult = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙丙丁戊己庚辛壬癸",
            baseLetterSpacingCells = 0.04f,
        )
        val punctTracking = metricsOf(punctResult).letterSpacingCells
        val plainTracking = metricsOf(plainResult).letterSpacingCells
        assertTrue(punctTracking < plainTracking)
        assertTrue(punctTracking >= TypographicRhythm.MIN_TRACKING_CELLS)
    }

    @Test
    fun `西文字距相对纯汉字放宽`() {
        // 红点：西文放宽档未生效，或放宽量方向写反，本断言红。
        val westernResult = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "abcdefgh",
            baseLetterSpacingCells = 0.04f,
        )
        val plainResult = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙丙丁戊己庚辛",
            baseLetterSpacingCells = 0.04f,
        )
        val westernTracking = metricsOf(westernResult).letterSpacingCells
        val plainTracking = metricsOf(plainResult).letterSpacingCells
        assertTrue(westernTracking > plainTracking)
        assertTrue(westernTracking <= TypographicRhythm.MAX_TRACKING_CELLS)
    }

    @Test
    fun `竖排字距随列宽收窄与放宽`() {
        // 红点：竖排未乘列宽随动系数，或窄列 / 宽列方向写反，本断言红。
        val narrow = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 5f,
            lineText = "甲乙丙丁戊己庚辛壬癸",
            vertical = true,
            baseLetterSpacingCells = 0.04f,
        )
        val wide = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 15f,
            lineText = "甲乙丙丁戊己庚辛壬癸",
            vertical = true,
            baseLetterSpacingCells = 0.04f,
        )
        assertTrue(metricsOf(narrow).letterSpacingCells < metricsOf(wide).letterSpacingCells)
    }

    @Test
    fun `单行字数过少按缺口缩字号`() {
        // 红点：短行未走反推档、字号未缩，或 from / to 对照缺失，本断言红。
        val result = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙丙",
        )
        assertTrue(result is RhythmResult.Adjusted)
        val adjusted = result as RhythmResult.Adjusted
        assertTrue(adjusted.metrics.fontSizePx < 16f)
        assertEquals(16f, adjusted.from.fontSizePx, 1e-6f)
        assertEquals(adjusted.metrics, adjusted.to)
        assertTrue(adjusted.reason.isNotBlank())
    }

    @Test
    fun `行距倍数超上限被夹取`() {
        // 红点：长行行距冲破上限仍放行，或夹取态 / 原因缺失，本断言红。
        val text = "甲".repeat(60)
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 60f, lineText = text)
        assertTrue(result is RhythmResult.Clamped)
        val clamped = result as RhythmResult.Clamped
        assertEquals(TypographicRhythm.MAX_LINE_HEIGHT_RATIO, clamped.metrics.lineHeightRatio, 1e-6f)
        assertTrue(clamped.reason.contains("行距"))
    }

    @Test
    fun `字号为零拒绝`() {
        // 红点：0 字号被兜底成默认字号 / Rhythmic，本断言红。
        val result = TypographicRhythm.plan(fontSizePx = 0f, lineWidthCells = 20f, lineText = "甲乙")
        assertTrue(result is RhythmResult.InsufficientData)
        val data = result as RhythmResult.InsufficientData
        assertTrue(data.reason.contains("字号"))
        assertTrue(data.reason.isNotBlank())
    }

    @Test
    fun `行宽为零拒绝`() {
        // 红点：0 行宽被兜底成默认宽度 / Rhythmic，本断言红。
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 0f, lineText = "甲乙")
        assertTrue(result is RhythmResult.InsufficientData)
        val data = result as RhythmResult.InsufficientData
        assertTrue(data.reason.contains("行宽"))
        assertTrue(data.reason.isNotBlank())
    }

    @Test
    fun `基线字距为负拒绝`() {
        // 红点：负字距被取绝对值 / 归零兜底，本断言红。
        val result = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 20f,
            lineText = "甲乙",
            baseLetterSpacingCells = -0.01f,
        )
        assertTrue(result is RhythmResult.InsufficientData)
        val data = result as RhythmResult.InsufficientData
        assertTrue(data.reason.contains("字距"))
        assertTrue(data.reason.isNotBlank())
    }

    @Test
    fun `单行字数为零拒绝`() {
        // 红点：纯空白行被兜底成空行 / Rhythmic，本断言红。
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 20f, lineText = "   ")
        assertTrue(result is RhythmResult.InsufficientData)
        val data = result as RhythmResult.InsufficientData
        assertTrue(data.reason.contains("字数"))
        assertTrue(data.reason.isNotBlank())
    }

    @Test
    fun `同参两次计算度量完全相同`() {
        // 红点：规则含隐藏状态 / 随机因子，同参两次四值漂移，本断言红。
        val first = TypographicRhythm.plan(16f, 20f, "甲乙丙丁戊己庚辛壬癸")
        val second = TypographicRhythm.plan(16f, 20f, "甲乙丙丁戊己庚辛壬癸")
        assertEquals(metricsOf(first), metricsOf(second))
    }

    @Test
    fun `确定性无隐藏状态两次结果一致`() {
        // 红点：sealed 态档位随调用次序漂移，两次整体结果不等，本断言红。
        val first = TypographicRhythm.plan(16f, 20f, "甲乙丙丁戊己", vertical = true)
        val second = TypographicRhythm.plan(16f, 20f, "甲乙丙丁戊己", vertical = true)
        assertEquals(first, second)
    }

    @Test
    fun `短行字号缩放不低于可读下限`() {
        // 红点：反推跌破字号下限仍继续缩，本断言红。
        val result = TypographicRhythm.plan(fontSizePx = 16f, lineWidthCells = 20f, lineText = "甲")
        val metrics = metricsOf(result)
        assertTrue(metrics.fontSizePx >= 16f * TypographicRhythm.SHORT_LINE_FONT_SCALE_MIN - 1e-6f)
        assertTrue(metrics.fontSizePx <= 16f)
    }

    @Test
    fun `竖排方向标记进入节奏规模快照`() {
        // 红点：竖排口径未透传到 scale 方向档，上层选错节奏谱系，本断言红。
        val result = TypographicRhythm.plan(
            fontSizePx = 16f,
            lineWidthCells = 10f,
            lineText = "甲乙丙丁戊己庚辛壬癸",
            vertical = true,
        )
        assertTrue(result is RhythmResult.Rhythmic)
        assertEquals(RhythmOrientation.Vertical, (result as RhythmResult.Rhythmic).scale.orientation)
    }
}
