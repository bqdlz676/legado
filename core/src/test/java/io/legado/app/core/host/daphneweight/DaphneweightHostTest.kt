package io.legado.app.core.host.daphneweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瑞香纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DaphneweightHostTest {

    private fun host() = DaphneweightHost()

    private fun inspect(h: DaphneweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `thirty depth on hundred paper resolves ready`() {
        val h = host()
        inspect(h, 30, 100)
        assertTrue(h.state.resolved)
        assertEquals(30, h.state.pressDepth)
        assertEquals(100, h.state.paperThickness)
        assertEquals(70, h.state.reliefHeight)
        assertFalse(h.state.through)
        assertEquals(60, h.state.suggestedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("daphneweight-ready", h.state.messageKey)
        assertEquals("daphneweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal to safe bound does not pierce`() {
        val h = host()
        inspect(h, 60, 100)
        assertFalse(h.state.through)
        assertEquals(40, h.state.reliefHeight)
        assertEquals(60, h.state.suggestedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth above safe bound pierces and suggests lighten`() {
        val h = host()
        inspect(h, 70, 100)
        assertTrue(h.state.through)
        assertEquals(30, h.state.reliefHeight)
        assertEquals(60, h.state.suggestedDepth)
        assertEquals(WeightReason.THROUGH, h.state.reason)
        assertEquals("daphneweight-through", h.state.messageKey)
        assertEquals("daphneweight-advice-lighten", h.state.adviceKey)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `thickness zero reports empty key`() {
        val h = host()
        inspect(h, 30, 0)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.THICKNESS_ZERO, h.state.reason)
        assertEquals("daphneweight-thickness-zero", h.state.messageKey)
        assertEquals("daphneweight-advice-set-thickness", h.state.adviceKey)
        assertEquals(WeightMark.THICKNESS_ZERO, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.state.suggestedDepth)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("daphneweight-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 30, -4)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `relief height stays paper minus depth`() {
        val h = host()
        inspect(h, 20, 80)
        assertEquals(60, h.state.reliefHeight)
        assertEquals(48, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `safe depth truncates by integer quotient`() {
        val h = host()
        inspect(h, 4, 7)
        assertEquals(4, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `pierce on small paper keeps suggested safe depth`() {
        val h = host()
        inspect(h, 10, 15)
        assertTrue(h.state.through)
        assertEquals(5, h.state.reliefHeight)
        assertEquals(9, h.state.suggestedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 30, 100)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 30, 100)
        inspect(h, 20, 80)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `through count accumulates`() {
        val h = host()
        inspect(h, 70, 100)
        inspect(h, 10, 15)
        assertEquals(2, h.stats.throughCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `zero depth on ready paper stays safe`() {
        val h = host()
        inspect(h, 0, 50)
        assertEquals(50, h.state.reliefHeight)
        assertEquals(30, h.state.suggestedDepth)
        assertFalse(h.state.through)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 30, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["throughCount"])
        assertEquals(0, snap["thicknessZeroCount"])
        assertEquals(0, snap["invalidCount"])
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 30, 100)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    // 对账 · 压穿件计数进快照键；压深与纸厚同时为负仍归非法输入。
    @Test
    fun `through snapshot keys and both negative invalid`() {
        val h = host()
        inspect(h, 70, 100)
        assertEquals(1, h.stats.snapshot()["throughCount"])
        assertEquals(1, h.stats.snapshot()["degradedCount"])
        inspect(h, -5, -4)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }
}
