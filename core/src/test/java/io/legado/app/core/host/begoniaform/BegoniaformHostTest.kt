package io.legado.app.core.host.begoniaform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓣式换算单测：正例（六瓣、十二瓣）/ 边界（十二瓣临界、奇数花径）/
 * 非法（瓣数负、花径负、超上限）三类齐，断言均为具体值。
 */
class BegoniaformHostTest {

    private val host = BegoniaformHost()
    private val funnel = BegoniaformStatsFunnel()

    @Test
    fun `six petals on 120mm bloom gives sixty degree per petal`() {
        val state = host.analyze(petalCount = 6, diameter = 120, nowMs = 1700000000000L)
        assertTrue(state is FormState.Ready)
        val model = (state as FormState.Ready).model
        assertEquals(6000, model.anglePerPetal)
        assertEquals(60, model.tipRadius)
        assertFalse(model.reduceNeeded)
    }

    @Test
    fun `twelve petals sit exactly on thirty degree boundary`() {
        val state = host.analyze(petalCount = 12, diameter = 100, nowMs = 1700000000001L)
        val model = (state as FormState.Ready).model
        assertEquals(3000, model.anglePerPetal)
        assertFalse(model.reduceNeeded)
    }

    @Test
    fun `thirteen petals fall below thirty degree and need reduction`() {
        val state = host.analyze(petalCount = 13, diameter = 100, nowMs = 1700000000002L)
        val model = (state as FormState.Ready).model
        assertEquals(2769, model.anglePerPetal)
        assertTrue(model.reduceNeeded)
    }

    @Test
    fun `zero petal count lands in empty state with suggestion`() {
        val state = host.analyze(petalCount = 0, diameter = 100, nowMs = 1700000000003L)
        assertTrue(state is FormState.Empty)
        val empty = state as FormState.Empty
        assertEquals("petal_count_zero", empty.reason)
        assertEquals("瓣数为 0：请先定下瓣数，再排海棠纹。", empty.suggestion)
        assertEquals(1700000000003L, empty.nowMs)
    }

    @Test
    fun `negative petal count fails`() {
        val state = host.analyze(petalCount = -3, diameter = 100, nowMs = 1700000000004L)
        assertTrue(state is FormState.Failed)
        val failed = state as FormState.Failed
        assertEquals("petal_count_negative", failed.reason)
        assertEquals(1700000000004L, failed.nowMs)
    }

    @Test
    fun `zero diameter lands in empty state`() {
        val state = host.analyze(petalCount = 6, diameter = 0, nowMs = 1700000000005L)
        assertTrue(state is FormState.Empty)
        assertEquals("diameter_invalid", (state as FormState.Empty).reason)
    }

    @Test
    fun `negative diameter lands in empty state`() {
        val state = host.analyze(petalCount = 6, diameter = -8, nowMs = 1700000000006L)
        assertTrue(state is FormState.Empty)
        assertEquals("diameter_invalid", (state as FormState.Empty).reason)
    }

    @Test
    fun `diameter over two thousand millimetres fails`() {
        val state = host.analyze(petalCount = 6, diameter = 2001, nowMs = 1700000000007L)
        assertTrue(state is FormState.Failed)
        assertEquals("diameter_overflow", (state as FormState.Failed).reason)
    }

    @Test
    fun `forty petals stay ready forty one degrade`() {
        val ready = host.analyze(petalCount = 40, diameter = 100, nowMs = 1700000000008L)
        assertTrue(ready is FormState.Ready)
        val degraded = host.analyze(petalCount = 41, diameter = 100, nowMs = 1700000000009L)
        assertTrue(degraded is FormState.Degraded)
        assertEquals("petals_too_dense", (degraded as FormState.Degraded).reason)
    }

    @Test
    fun `odd diameter truncates tip radius toward floor`() {
        val state = host.analyze(petalCount = 6, diameter = 121, nowMs = 1700000000010L)
        val model = (state as FormState.Ready).model
        assertEquals(60, model.tipRadius)
    }

    @Test
    fun `thirty six petals give one thousand centi degree angle`() {
        val state = host.analyze(petalCount = 36, diameter = 90, nowMs = 1700000000011L)
        val model = (state as FormState.Ready).model
        assertEquals(1000, model.anglePerPetal)
    }

    @Test
    fun `sixty petals degrade and still need reduction`() {
        val state = host.analyze(petalCount = 60, diameter = 90, nowMs = 1700000000012L)
        assertTrue(state is FormState.Degraded)
        val model = (state as FormState.Degraded).model
        assertEquals(600, model.anglePerPetal)
        assertTrue(model.reduceNeeded)
    }

    @Test
    fun `funnel tallies four states and reduce count with integer mean`() {
        val items = listOf(
            host.analyze(6, 120, 1700000000013L),
            host.analyze(41, 120, 1700000000014L),
            host.analyze(0, 120, 1700000000015L),
            host.analyze(-1, 120, 1700000000016L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.reduceCount)
        assertEquals(1719, stats.averageAngle())
    }

    @Test
    fun `empty funnel reports zero mean and zero total`() {
        val stats = funnel.tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.averageAngle())
        assertEquals(0, stats.reduceCount)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val snapshot = BegoniaformStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["reduceCount"])
        assertEquals(0, snapshot["averageAngle"])
    }

    @Test
    fun `ready model echoes injected timestamp`() {
        val state = host.analyze(6, 120, 1700000000017L)
        assertEquals(1700000000017L, (state as FormState.Ready).model.nowMs)
    }

    @Test
    fun `two petals give one eighty degree per petal`() {
        val state = host.analyze(petalCount = 2, diameter = 80, nowMs = 1700000000018L)
        val model = (state as FormState.Ready).model
        assertEquals(18000, model.anglePerPetal)
        assertEquals(40, model.tipRadius)
    }

    @Test
    fun `diameter at upper bound two thousand stays ready`() {
        val state = host.analyze(petalCount = 6, diameter = 2000, nowMs = 1700000000019L)
        assertTrue(state is FormState.Ready)
        assertEquals(1000, (state as FormState.Ready).model.tipRadius)
    }

    @Test
    fun `single petal computes full circle angle`() {
        val state = host.analyze(petalCount = 1, diameter = 60, nowMs = 1700000000020L)
        val model = (state as FormState.Ready).model
        assertEquals(36000, model.anglePerPetal)
        assertEquals(30, model.tipRadius)
        assertFalse(model.reduceNeeded)
    }
}
