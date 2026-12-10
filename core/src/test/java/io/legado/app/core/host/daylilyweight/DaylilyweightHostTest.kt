package io.legado.app.core.host.daylilyweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 萱草纹压深配重纯 JVM 单测：正例（压深合规）/ 边界（压深恰等于临界、零压深、薄纸）/
 * 非法（压深为负、纸厚为负、纸厚为零）三类齐，断言均为具体值。
 */
class DaylilyweightHostTest {

    private fun host() = DaylilyweightHost()

    private fun inspect(h: DaylilyweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
    }

    @Test
    fun `ready even depth on ten paper`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `pierced seven depth on ten paper`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(6, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(WeightMark.PIERCED, h.lastMark)
        assertEquals("daylilyweight-pierced", h.lastHint)
        assertEquals(1, h.stats.pierceCount)
    }

    @Test
    fun `shallow depth ready`() {
        val h = host()
        inspect(h, 3, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.reliefHeight)
        assertEquals(3, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `zero depth ready`() {
        val h = host()
        inspect(h, 0, 10)
        assertEquals(6, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `empty when paper thickness zero`() {
        val h = host()
        inspect(h, 5, 0)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals("daylilyweight-thickness-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `failed when press depth negative`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("daylilyweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when paper thickness negative`() {
        val h = host()
        inspect(h, 5, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `depth equal threshold ready`() {
        val h = host()
        inspect(h, 9, 15)
        assertEquals(9, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(6, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `pierced ten depth on fifteen paper`() {
        val h = host()
        inspect(h, 10, 15)
        assertEquals(9, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(6, h.state.reliefHeight)
        assertEquals(9, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thin paper four depth pierced`() {
        val h = host()
        inspect(h, 4, 5)
        assertEquals(3, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(2, h.state.reliefHeight)
        assertEquals(3, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thin paper three depth ready`() {
        val h = host()
        inspect(h, 3, 5)
        assertEquals(3, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(2, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `minimal depth on two paper ready`() {
        val h = host()
        inspect(h, 1, 2)
        assertEquals(1, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `two depth on two paper pierced`() {
        val h = host()
        inspect(h, 2, 2)
        assertEquals(1, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(1, h.state.reliefHeight)
        assertEquals(1, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `deep press on thick paper ready`() {
        val h = host()
        inspect(h, 8, 20)
        assertEquals(12, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(5, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `pierced thin paper suggests one`() {
        val h = host()
        inspect(h, 1, 1)
        assertEquals(0, h.state.thresholdDepth)
        assertTrue(h.state.pierced)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(1, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.thresholdDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    // 对账 · 压穿件计数进快照键；压深纸厚同时为负仍归非法输入。
    @Test
    fun `pierce snapshot keys and both negative invalid`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(1, h.stats.snapshot()["pierceCount"])
        assertEquals(1, h.stats.snapshot()["degradedCount"])
        inspect(h, -1, -1)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }
}
