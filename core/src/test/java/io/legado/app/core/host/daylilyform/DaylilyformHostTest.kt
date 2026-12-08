package io.legado.app.core.host.daylilyform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 萱草纹花位排布纯 JVM 单测：正例（间距合度）/ 边界（单花、间距恰为 6、除不尽余长）/
 * 非法（花数为负、茎长为负、花数为零、茎长为零）三类齐，断言均为具体值。
 */
class DaylilyformHostTest {

    private fun host() = DaylilyformHost()

    private fun inspect(h: DaylilyformHost, flowers: Int, stem: Int, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(flowerCount = flowers, stemLength = stem, nowMs = nowMs))
    }

    @Test
    fun `ready ten flowers on one twenty stem`() {
        val h = host()
        inspect(h, 10, 120)
        assertEquals(12, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertFalse(h.state.needReduce)
        assertEquals(10, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `degraded twenty one flowers on one twenty stem`() {
        val h = host()
        inspect(h, 21, 120)
        assertEquals(5, h.state.spacing)
        assertEquals(15, h.state.remainderTail)
        assertTrue(h.state.needReduce)
        assertEquals(20, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(FormMark.TOO_DENSE, h.lastMark)
        assertEquals("daylilyform-too-dense", h.lastHint)
        assertEquals(1, h.stats.reduceCount)
    }

    @Test
    fun `single flower spans whole stem`() {
        val h = host()
        inspect(h, 1, 30)
        assertEquals(30, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertFalse(h.state.needReduce)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `spacing exactly six stays ready`() {
        val h = host()
        inspect(h, 5, 30)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `five flowers on twenty five stem too dense`() {
        val h = host()
        inspect(h, 5, 25)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertTrue(h.state.needReduce)
        assertEquals(4, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `empty when flower count is zero`() {
        val h = host()
        inspect(h, 0, 120)
        assertEquals(FormMark.FLOWER_ZERO, h.lastMark)
        assertEquals("daylilyform-flower-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.flowerZeroCount)
    }

    @Test
    fun `empty when stem length is zero`() {
        val h = host()
        inspect(h, 5, 0)
        assertEquals(FormMark.STEM_ZERO, h.lastMark)
        assertEquals("daylilyform-stem-zero", h.lastHint)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.stemZeroCount)
    }

    @Test
    fun `failed when flower count negative`() {
        val h = host()
        inspect(h, -2, 30)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals("daylilyform-invalid-input", h.lastHint)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when stem length negative`() {
        val h = host()
        inspect(h, 5, -3)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative both inputs still failed`() {
        val h = host()
        inspect(h, -1, -99)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(FormMark.INVALID, h.lastMark)
    }

    @Test
    fun `remainder tail on uneven stem`() {
        val h = host()
        inspect(h, 3, 20)
        assertEquals(6, h.state.spacing)
        assertEquals(2, h.state.remainderTail)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `four flowers on twenty stem dense`() {
        val h = host()
        inspect(h, 4, 20)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertTrue(h.state.needReduce)
        assertEquals(3, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `short stem trims to one flower`() {
        val h = host()
        inspect(h, 1, 5)
        assertEquals(5, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `two flowers on eleven stem dense`() {
        val h = host()
        inspect(h, 2, 11)
        assertEquals(5, h.state.spacing)
        assertEquals(1, h.state.remainderTail)
        assertTrue(h.state.needReduce)
        assertEquals(1, h.state.advisedCount)
        assertEquals(FormStage.Degraded, h.stage)
    }

    @Test
    fun `per flower baseline offsets`() {
        val h = host()
        inspect(h, 4, 24)
        assertEquals(6, h.state.spacing)
        assertEquals(0, h.spacingAt(0))
        assertEquals(6, h.spacingAt(1))
        assertEquals(18, h.spacingAt(3))
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        inspect(h, 10, 120)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.state.spacing)
        assertEquals(0, h.state.remainderTail)
        assertFalse(h.state.needReduce)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 10, 120)
        h.dispatch(FormEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(FormMark.READY, h.lastMark)
    }

    // 对账 · 负下标按零起算；就绪计数进快照键。
    @Test
    fun `negative index clamps to zero and snapshot keys`() {
        val h = host()
        inspect(h, 10, 120)
        assertEquals(0, h.spacingAt(-1))
        assertEquals(1, h.stats.snapshot()["readyCount"])
        assertEquals(1, h.stats.snapshot()["eventTotal"])
    }
}
