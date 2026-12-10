package io.legado.app.core.host.oiljarblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试：覆盖六类情形识别、安全值恢复、夹紧边界、
 * 正常放行、幂等与批量空态。时间戳统一取 4000L。
 */
class OiljarblankHostTest {

    private val host = OiljarblankHost()
    private val nowMs = 4000L

    @Test
    fun `槽长为零识别为空榨槽`() {
        val state = host.resolve(BlankInput(0.0, 200.0, 40.0, 80.0), nowMs)
        assertEquals(BlankCase.EMPTY_TROUGH, state.case)
    }

    @Test
    fun `槽宽为零识别为空榨槽`() {
        val state = host.resolve(BlankInput(300.0, 0.0, 40.0, 80.0), nowMs)
        assertEquals(BlankCase.EMPTY_TROUGH, state.case)
    }

    @Test
    fun `楔厚为零识别为零楔厚`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 0.0, 80.0), nowMs)
        assertEquals(BlankCase.ZERO_WEDGE, state.case)
    }

    @Test
    fun `料层为负识别为负料层`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 40.0, -6.0), nowMs)
        assertEquals(BlankCase.NEGATIVE_LAYER, state.case)
    }

    @Test
    fun `四项全 NaN 识别为全缺`() {
        val state = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN), nowMs
        )
        assertEquals(BlankCase.ALL_NAN, state.case)
    }

    @Test
    fun `参数超上限识别为极巨`() {
        val state = host.resolve(BlankInput(5000.0, 200.0, 40.0, 80.0), nowMs)
        assertEquals(BlankCase.OVERSIZED, state.case)
    }

    @Test
    fun `参数低于下限识别为极微`() {
        val state = host.resolve(BlankInput(300.0, 0.001, 40.0, 80.0), nowMs)
        assertEquals(BlankCase.TINY, state.case)
    }

    @Test
    fun `空榨槽恢复后长宽为正有限值`() {
        val state = host.resolve(BlankInput(0.0, 0.0, 40.0, 80.0), nowMs)
        assertTrue(state.safeLengthMm > 0.0)
        assertTrue(state.safeWidthMm > 0.0)
        assertFalse(state.safeLengthMm.isNaN())
        assertFalse(state.safeWidthMm.isNaN())
    }

    @Test
    fun `零楔厚恢复为默认正楔厚`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 0.0, 80.0), nowMs)
        assertEquals(40.0, state.safeWedgeMm, 1.0e-9)
    }

    @Test
    fun `负料层恢复为正料层`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 40.0, -6.0), nowMs)
        assertTrue(state.safeLayerMm > 0.0)
    }

    @Test
    fun `全缺参数恢复为四项默认值`() {
        val state = host.resolve(
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN), nowMs
        )
        assertEquals(300.0, state.safeLengthMm, 1.0e-9)
        assertEquals(200.0, state.safeWidthMm, 1.0e-9)
        assertEquals(40.0, state.safeWedgeMm, 1.0e-9)
        assertEquals(80.0, state.safeLayerMm, 1.0e-9)
    }

    @Test
    fun `极巨参数夹紧到标定上限`() {
        val state = host.resolve(BlankInput(5000.0, 9000.0, 400.0, 600.0), nowMs)
        assertEquals(2000.0, state.safeLengthMm, 1.0e-9)
        assertEquals(2000.0, state.safeWidthMm, 1.0e-9)
        assertEquals(120.0, state.safeWedgeMm, 1.0e-9)
        assertEquals(300.0, state.safeLayerMm, 1.0e-9)
    }

    @Test
    fun `极微参数夹紧到标定下限`() {
        val state = host.resolve(BlankInput(0.001, 0.001, 0.001, 0.001), nowMs)
        assertEquals(10.0, state.safeLengthMm, 1.0e-9)
        assertEquals(10.0, state.safeWidthMm, 1.0e-9)
        assertEquals(1.0, state.safeWedgeMm, 1.0e-9)
        assertEquals(1.0, state.safeLayerMm, 1.0e-9)
    }

    @Test
    fun `安全值全部有限且非负`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 40.0, 80.0), nowMs)
        listOf(
            state.safeLengthMm, state.safeWidthMm,
            state.safeWedgeMm, state.safeLayerMm
        ).forEach {
            assertFalse(it.isNaN())
            assertFalse(it.isInfinite())
            assertTrue(it >= 0.0)
        }
    }

    @Test
    fun `正常输入放行不标记兜底`() {
        val state = host.resolve(BlankInput(300.0, 200.0, 40.0, 80.0), nowMs)
        assertNull(state.case)
        assertFalse(state.recovered)
    }

    @Test
    fun `相同入参两次兜底结果等值幂等`() {
        val input = BlankInput(5000.0, 200.0, 40.0, 80.0)
        val first = host.resolve(input, nowMs)
        val second = host.resolve(input, nowMs)
        assertEquals(first.case, second.case)
        assertEquals(first.safeLengthMm, second.safeLengthMm, 1.0e-9)
        assertEquals(first.safeWedgeMm, second.safeWedgeMm, 1.0e-9)
    }

    @Test
    fun `批量空列表返回空集合`() {
        val states = host.resolveAll(emptyList(), nowMs)
        assertTrue(states.isEmpty())
    }

    @Test
    fun `批量六条坏输入各返回确定对象`() {
        val inputs = listOf(
            BlankInput(0.0, 200.0, 40.0, 80.0),
            BlankInput(300.0, 200.0, 0.0, 80.0),
            BlankInput(300.0, 200.0, 40.0, -6.0),
            BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN),
            BlankInput(5000.0, 200.0, 40.0, 80.0),
            BlankInput(300.0, 0.001, 40.0, 80.0)
        )
        val states = host.resolveAll(inputs, nowMs)
        assertEquals(6, states.size)
        states.forEach { assertNotNull(it.case) }
    }

    @Test
    fun `统计件按情形累计命中次数`() {
        host.resolve(BlankInput(0.0, 200.0, 40.0, 80.0), nowMs)
        host.resolve(BlankInput(300.0, 200.0, 0.0, 80.0), nowMs)
        host.resolve(BlankInput(300.0, 200.0, 40.0, -6.0), nowMs)
        val stats = host.stats()
        assertEquals(3, stats.handledCount)
        assertEquals(1, stats.emptyTroughCount)
        assertEquals(1, stats.zeroWedgeCount)
        assertEquals(1, stats.negativeLayerCount)
    }

    @Test
    fun `统计空态计数全零`() {
        val stats = OiljarblankStats.Empty
        assertEquals(0, stats.handledCount)
        assertEquals(0, stats.recoveredByCase())
        assertEquals(0.0, stats.recoveredRatio(), 0.0)
    }

    @Test
    fun `reset clears counts and restores empty state`() {
        host.resolve(BlankInput(0.0, 200.0, 40.0, 80.0), nowMs)
        host.resolve(BlankInput(300.0, 200.0, 0.0, 80.0), nowMs)
        val empty = host.reset(nowMs)
        val stats = host.stats()
        assertEquals(0, stats.handledCount)
        assertEquals(0, stats.recoveredCount)
        assertNull(stats.lastCase)
        assertEquals("未处理入参", empty.note)
        assertEquals("未处理入参", host.current().note)
    }

    @Test
    fun `stats recovered count ratio and last case`() {
        host.resolve(BlankInput(300.0, 200.0, 40.0, 80.0), nowMs)
        host.resolve(BlankInput(0.0, 200.0, 40.0, 80.0), nowMs)
        host.resolve(BlankInput(300.0, 200.0, 0.0, 80.0), nowMs)
        val stats = host.stats()
        assertEquals(3, stats.handledCount)
        assertEquals(2, stats.recoveredCount)
        assertEquals(2, stats.recoveredByCase())
        assertEquals(2.0 / 3.0, stats.recoveredRatio(), 1e-9)
        assertEquals(BlankCase.ZERO_WEDGE, stats.lastCase)
    }

    @Test
    fun `note text and current state mirror latest`() {
        val missing = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN, Double.NaN), nowMs)
        assertEquals("参数全缺，四项均回默认尺度", missing.note)
        assertEquals(missing.case, host.current().case)
        assertEquals(missing.safeLengthMm, host.current().safeLengthMm, 1e-9)
    }
}
