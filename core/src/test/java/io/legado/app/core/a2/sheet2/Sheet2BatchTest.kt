package io.legado.app.core.a2.sheet2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 半屏面板高度 / 吸附纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：自然高度未触顶走 Assumed、超高走 Clamped、坏输入走
 * Invalid 且带兜底值；余量不为负；夹取与展开判定；就近吸附与抛掷步进。非法类用例
 * 断言「不抛异常且落到 Invalid 或 Clamped」。每条标注改坏哪条规则会让它红。
 */
class Sheet2BatchTest {

    @Test
    fun `①自然高度未触顶判 Assumed 且余量等于最大高减内容高`() {
        // 红点：未触顶被误判夹取，或余量算反，断言会红。
        val outcome = PanelHeight.measure(contentHeight = 300.0, screenHeight = 800.0, maxRatio = 0.6)
        assertTrue(outcome is PanelHeight.HeightOutcome.Assumed)
        val assumed = outcome as PanelHeight.HeightOutcome.Assumed
        assertEquals(300.0, assumed.heightPx, 1e-9)
        assertEquals(180.0, assumed.slackPx, 1e-9)
    }

    @Test
    fun `②内容超高被夹取到最大高度判 Clamped`() {
        // 红点：超高内容未夹顶，落点仍给自然高，断言会红。
        val outcome = PanelHeight.measure(contentHeight = 900.0, screenHeight = 800.0, maxRatio = 0.6)
        assertTrue(outcome is PanelHeight.HeightOutcome.Clamped)
        val clamped = outcome as PanelHeight.HeightOutcome.Clamped
        assertEquals(480.0, clamped.heightPx, 1e-9)
        assertEquals("content-above-max", clamped.reason)
    }

    @Test
    fun `③屏高非正返回 Invalid 且兜底为零`() {
        // 红点：屏高 ≤0 仍走进高度比较，断言会红。
        val outcome = PanelHeight.measure(300.0, -1.0, 0.6)
        assertTrue(outcome is PanelHeight.HeightOutcome.Invalid)
        val invalid = outcome as PanelHeight.HeightOutcome.Invalid
        assertEquals("screenHeight", invalid.field)
        assertEquals(0.0, invalid.fallback, 1e-9)
    }

    @Test
    fun `④内容高非有限值返回 Invalid 不抛异常`() {
        // 红点：NaN 内容高参与比较穿出异常，断言会红。
        val outcome = PanelHeight.measure(Double.NaN, 800.0, 0.6)
        assertTrue(outcome is PanelHeight.HeightOutcome.Invalid)
        assertEquals("contentHeight", (outcome as PanelHeight.HeightOutcome.Invalid).field)
    }

    @Test
    fun `⑤最大比例越界返回 Invalid`() {
        // 红点：比例 >1 或 ≤0 仍换算最大高，断言会红。
        val tooLarge = PanelHeight.measure(100.0, 800.0, 1.5)
        assertTrue(tooLarge is PanelHeight.HeightOutcome.Invalid)
        val nonPositive = PanelHeight.measure(100.0, 800.0, 0.0)
        assertTrue(nonPositive is PanelHeight.HeightOutcome.Invalid)
    }

    @Test
    fun `⑥内容高于可视区余量为正`() {
        // 红点：余量算成负或漏减可视高，断言会红。
        val outcome = PanelHeight.remainingSlack(contentHeight = 500.0, visibleHeight = 320.0)
        assertTrue(outcome is PanelHeight.SlackOutcome.Assumed)
        assertEquals(180.0, (outcome as PanelHeight.SlackOutcome.Assumed).slackPx, 1e-9)
    }

    @Test
    fun `⑦内容不超可视区余量夹到零`() {
        // 红点：余量出现负值，断言会红。
        val outcome = PanelHeight.remainingSlack(contentHeight = 200.0, visibleHeight = 320.0)
        assertTrue(outcome is PanelHeight.SlackOutcome.Assumed)
        assertEquals(0.0, (outcome as PanelHeight.SlackOutcome.Assumed).slackPx, 1e-9)
    }

    @Test
    fun `⑧余量输入非法返回 Invalid`() {
        // 红点：负高走进余量减法，断言会红。
        val outcome = PanelHeight.remainingSlack(contentHeight = -5.0, visibleHeight = 100.0)
        assertTrue(outcome is PanelHeight.SlackOutcome.Invalid)
        assertEquals("contentHeight", (outcome as PanelHeight.SlackOutcome.Invalid).field)
    }

    @Test
    fun `⑨夹取函数区间内保留候选值`() {
        // 红点：区间内候选被错误压低或抬高，断言会红。
        assertEquals(120.0, PanelHeight.clampHeight(120.0, 40.0, 300.0), 1e-9)
    }

    @Test
    fun `⑩夹取函数超顶落到天花板`() {
        // 红点：候选超顶未夹到 ceiling，断言会红。
        assertEquals(300.0, PanelHeight.clampHeight(420.0, 40.0, 300.0), 1e-9)
    }

    @Test
    fun `⑪夹取函数遇非有限输入回退地板`() {
        // 红点：NaN 候选穿出比较异常，断言会红。
        assertEquals(40.0, PanelHeight.clampHeight(Double.NaN, 40.0, 300.0), 1e-9)
    }

    @Test
    fun `⑫当前未到顶且内容更多判可展开`() {
        // 红点：可展开条件漏判内容余量，断言会红。
        assertTrue(PanelHeight.canExpand(currentHeight = 200.0, contentHeight = 360.0, maxHeight = 480.0))
    }

    @Test
    fun `⑬已到顶判不可再展开`() {
        // 红点：到顶后仍报可展开，断言会红。
        assertFalse(PanelHeight.canExpand(currentHeight = 480.0, contentHeight = 600.0, maxHeight = 480.0))
    }

    @Test
    fun `⑭就近吸附命中距离最近档位`() {
        // 红点：档位距离比较选错方向，命中错误档位，断言会红。
        val tiers = TierSnap.defaultTiers()
        val outcome = TierSnap.resolve(currentHeight = 460.0, screenHeight = 800.0, tiers = tiers)
        assertTrue(outcome is TierSnap.SnapOutcome.Assumed)
        // 依主件 KDoc L45「差值最小的档」：460 距 mid(440) gap20，近于 low(280)/high(640) gap180，命中 mid。
        assertEquals("mid", (outcome as TierSnap.SnapOutcome.Assumed).tierLabel)
    }

    @Test
    fun `⑮抛掷上抛跳一档且记录器分桶归集`() {
        // 红点：抛掷方向反了，或记录器把三态混进同一桶，断言会红。
        val step = TierSnap.flingStep(velocityPxPerSec = 600.0, currentIndex = 0, tierCount = 3)
        assertTrue(step is TierSnap.SnapOutcome.Assumed)
        assertEquals(1, (step as TierSnap.SnapOutcome.Assumed).heightPx.toInt())

        val recorder = SheetPanelStats.Recorder()
        recorder.record(PanelHeight.measure(300.0, 800.0, 0.6))
        recorder.record(PanelHeight.measure(900.0, 800.0, 0.6))
        recorder.record(PanelHeight.measure(Double.NaN, 800.0, 0.6))
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.measuredCount)
        assertEquals(1, snapshot.assumedCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.invalidCount)
        assertFalse(recorder.hasValidEntry().not())
    }
}
