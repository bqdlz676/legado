package io.legado.app.core.host.hoopframeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绣地兜底纯 JVM 单测：六种异常输入各返确定对象，夹紧后的值逐条断言。
 */
class HoopframeblankHostTest {

    private fun host() = HoopframeblankHost()

    private fun inspect(
        h: HoopframeblankHost,
        width: Double,
        height: Double,
        spacing: Double,
        thread: Double,
        nowMs: Long = 0L,
    ) {
        h.dispatch(BlankEvent.Inspect(widthMm = width, heightMm = height, spacingMm = spacing, threadMm = thread, nowMs = nowMs))
    }

    @Test
    fun `initial state ready and normal`() {
        val h = host()
        assertEquals(BlankReason.NORMAL, h.state.reason)
        assertFalse(h.state.recovered)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal parameters keep raw values`() {
        val h = host()
        inspect(h, 50.0, 30.0, 2.0, 0.2)
        assertEquals(BlankReason.NORMAL, h.state.reason)
        assertFalse(h.state.recovered)
        assertEquals("正常", h.state.caseLabel)
        assertEquals(50.0, h.state.safeWidthMm, 1e-9)
        assertEquals(30.0, h.state.safeHeightMm, 1e-9)
        assertEquals(2.0, h.state.safeSpacingMm, 1e-9)
        assertEquals(0.2, h.state.safeThreadMm, 1e-9)
        assertEquals(BlankMark.NORMAL, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero width falls back to empty ground`() {
        val h = host()
        inspect(h, 0.0, 30.0, 2.0, 0.2)
        assertEquals(BlankReason.EMPTY_GROUND, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("空绣地", h.state.caseLabel)
        assertEquals("hoopframeblank-empty-ground", h.state.messageKey)
        assertEquals("hoopframeblank-advice-set-ground", h.state.adviceKey)
        assertEquals(100.0, h.state.safeWidthMm, 1e-9)
        assertEquals(100.0, h.state.safeHeightMm, 1e-9)
        assertEquals(2.0, h.state.safeSpacingMm, 1e-9)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `zero height falls back to empty ground`() {
        val h = host()
        inspect(h, 50.0, 0.0, 2.0, 0.2)
        assertEquals(BlankReason.EMPTY_GROUND, h.state.reason)
        assertEquals(1, h.stats.emptyGroundCount)
    }

    @Test
    fun `zero spacing falls back to default spacing`() {
        val h = host()
        inspect(h, 50.0, 30.0, 0.0, 0.2)
        assertEquals(BlankReason.ZERO_SPACING, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("零针距", h.state.caseLabel)
        assertEquals(2.0, h.state.safeSpacingMm, 1e-9)
        assertEquals(0.2, h.state.safeThreadMm, 1e-9)
        assertEquals(1, h.stats.zeroSpacingCount)
    }

    @Test
    fun `negative spacing lands on zero spacing branch`() {
        val h = host()
        inspect(h, 50.0, 30.0, -1.0, 0.2)
        assertEquals(BlankReason.ZERO_SPACING, h.state.reason)
        assertEquals(2.0, h.state.safeSpacingMm, 1e-9)
    }

    @Test
    fun `oversize width in zero spacing and negative thread branches clamps to max`() {
        val h = host()
        inspect(h, 1000000.0, 1000000.0, 0.0, 0.2)
        assertEquals(BlankReason.ZERO_SPACING, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals(100000.0, h.state.safeWidthMm, 1e-9)
        assertEquals(100000.0, h.state.safeHeightMm, 1e-9)
        assertEquals(BlankMark.ZERO_SPACING, h.lastMark)

        val h2 = host()
        inspect(h2, 1000000.0, 30.0, 2.0, -0.3)
        assertEquals(BlankReason.NEGATIVE_THREAD, h2.state.reason)
        assertTrue(h2.state.recovered)
        assertEquals(100000.0, h2.state.safeWidthMm, 1e-9)
        assertEquals(BlankMark.NEGATIVE_THREAD, h2.lastMark)
    }

    @Test
    fun `negative thread falls back to default thread`() {
        val h = host()
        inspect(h, 50.0, 30.0, 2.0, -0.3)
        assertEquals(BlankReason.NEGATIVE_THREAD, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("负线粗", h.state.caseLabel)
        assertEquals(0.2, h.state.safeThreadMm, 1e-9)
        assertEquals(1, h.stats.negativeThreadCount)
    }

    @Test
    fun `all nan parameters fall back to defaults`() {
        val h = host()
        inspect(h, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankReason.ALL_NAN, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("参数全 NaN", h.state.caseLabel)
        assertEquals(100.0, h.state.safeWidthMm, 1e-9)
        assertEquals(100.0, h.state.safeHeightMm, 1e-9)
        assertEquals(2.0, h.state.safeSpacingMm, 1e-9)
        assertEquals(0.2, h.state.safeThreadMm, 1e-9)
        assertEquals(0.0, h.state.rawWidthMm, 1e-9)
        assertEquals(1, h.stats.allNanCount)
    }

    @Test
    fun `partial nan also falls back to all nan`() {
        val h = host()
        inspect(h, 50.0, Double.NaN, 2.0, 0.2)
        assertEquals(BlankReason.ALL_NAN, h.state.reason)
        assertEquals(100.0, h.state.safeHeightMm, 1e-9)
    }

    @Test
    fun `extreme large dimension clamps to max limit`() {
        val h = host()
        inspect(h, 200000.0, 30.0, 2.0, 0.2)
        assertEquals(BlankReason.EXTREME_LARGE, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("极巨超上限", h.state.caseLabel)
        assertEquals(100000.0, h.state.safeWidthMm, 1e-9)
        assertEquals(30.0, h.state.safeHeightMm, 1e-9)
        assertEquals(1, h.stats.extremeLargeCount)
    }

    @Test
    fun `extreme small dimension lifts to min limit`() {
        val h = host()
        inspect(h, 0.0001, 30.0, 2.0, 0.2)
        assertEquals(BlankReason.EXTREME_SMALL, h.state.reason)
        assertTrue(h.state.recovered)
        assertEquals("极微低于下限", h.state.caseLabel)
        assertEquals(0.001, h.state.safeWidthMm, 1e-9)
        assertEquals(1, h.stats.extremeSmallCount)
    }

    @Test
    fun `factory empty ground returns definite object`() {
        val h = host()
        val r = h.emptyGround()
        assertEquals(BlankReason.EMPTY_GROUND, r.reason)
        assertTrue(r.recovered)
        assertEquals(100.0, r.safeWidthMm, 1e-9)
    }

    @Test
    fun `factory zero spacing returns definite object`() {
        val h = host()
        val r = h.zeroSpacing()
        assertEquals(BlankReason.ZERO_SPACING, r.reason)
        assertEquals(2.0, r.safeSpacingMm, 1e-9)
    }

    @Test
    fun `factory negative thread returns definite object`() {
        val h = host()
        val r = h.negativeThread()
        assertEquals(BlankReason.NEGATIVE_THREAD, r.reason)
        assertEquals(0.2, r.safeThreadMm, 1e-9)
    }

    @Test
    fun `factory all nan returns definite object`() {
        val h = host()
        val r = h.allNan()
        assertEquals(BlankReason.ALL_NAN, r.reason)
        assertEquals(0.2, r.safeThreadMm, 1e-9)
    }

    @Test
    fun `factory extreme large returns clamped object`() {
        val h = host()
        val r = h.extremeLarge()
        assertEquals(BlankReason.EXTREME_LARGE, r.reason)
        assertEquals(100000.0, r.safeWidthMm, 1e-9)
    }

    @Test
    fun `factory extreme small returns lifted object`() {
        val h = host()
        val r = h.extremeSmall()
        assertEquals(BlankReason.EXTREME_SMALL, r.reason)
        assertEquals(0.001, r.safeWidthMm, 1e-9)
    }

    @Test
    fun `same input twice yields identical safe values`() {
        val h = host()
        inspect(h, 200000.0, 30.0, 2.0, 0.2)
        val first = h.state.copy()
        inspect(h, 200000.0, 30.0, 2.0, 0.2)
        assertEquals(first.safeWidthMm, h.state.safeWidthMm, 1e-9)
        assertEquals(first.safeHeightMm, h.state.safeHeightMm, 1e-9)
        assertEquals(2, h.stats.recoveredCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 0.0, 30.0, 2.0, 0.2)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankReason.NORMAL, h.state.reason)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyGroundCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 0.0, 30.0, 2.0, 0.2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["normalCount"])
        assertEquals(1, snap["recoveredCount"])
        assertEquals(1, snap["emptyGroundCount"])
        assertEquals(0, snap["allNanCount"])
    }

    // 对账 · 最近提示码随归因切换：正常参数落正常键。
    @Test
    fun `last hint tracks normal reason`() {
        val h = host()
        inspect(h, 50.0, 30.0, 2.0, 0.2)
        assertEquals("hoopframeblank-normal", h.lastHint)
        assertEquals(1, h.stats.normalCount)
        assertEquals(0, h.stats.recoveredCount)
    }

    // 对账 · 兜底与正常分桶并存：一条兜底一条正常，两桶各计一；快照九键齐备。
    @Test
    fun `recovered and normal buckets coexist`() {
        val h = host()
        inspect(h, 0.0, 30.0, 2.0, 0.2)
        inspect(h, 50.0, 30.0, 2.0, 0.2)
        assertEquals(1, h.stats.recoveredCount)
        assertEquals(1, h.stats.normalCount)
        assertEquals(
            setOf(
                "eventTotal", "normalCount", "recoveredCount", "emptyGroundCount",
                "zeroSpacingCount", "negativeThreadCount", "allNanCount",
                "extremeLargeCount", "extremeSmallCount",
            ),
            h.stats.snapshot().keys,
        )
    }
}
