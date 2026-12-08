package io.legado.app.core.host.begoniastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 枝层换算单测：正例（等分层高）/ 边界（层高等于花径、余高）/
 * 非法（花数负、枝距负、超上限）三类齐，断言均为具体值。
 */
class BegoniastepHostTest {

    private val host = BegoniastepHost()
    private val funnel = BegoniastepStatsFunnel()

    @Test
    fun `five flowers on one hundred spacing give even layer`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 100, diameter = 20, nowMs = 1700000001000L)
        assertTrue(state is StepState.Ready)
        val model = (state as StepState.Ready).model
        assertEquals(20, model.layerHeight)
        assertEquals(0, model.remainder)
        assertFalse(model.reduceNeeded)
    }

    @Test
    fun `fourflowers give twenty five layer height`() {
        val state = host.analyze(flowerCount = 4, branchSpacing = 100, diameter = 20, nowMs = 1700000001001L)
        val model = (state as StepState.Ready).model
        assertEquals(25, model.layerHeight)
        assertEquals(0, model.remainder)
    }

    @Test
    fun `layer below diameter triggers flower reduction`() {
        val state = host.analyze(flowerCount = 8, branchSpacing = 100, diameter = 15, nowMs = 1700000001002L)
        val model = (state as StepState.Ready).model
        assertEquals(12, model.layerHeight)
        assertTrue(model.reduceNeeded)
    }

    @Test
    fun `layer equal to diameter does not trigger reduction`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 100, diameter = 20, nowMs = 1700000001003L)
        val model = (state as StepState.Ready).model
        assertEquals(20, model.layerHeight)
        assertFalse(model.reduceNeeded)
    }

    @Test
    fun `zero flower count lands in empty state`() {
        val state = host.analyze(flowerCount = 0, branchSpacing = 100, diameter = 20, nowMs = 1700000001004L)
        assertTrue(state is StepState.Empty)
        val empty = state as StepState.Empty
        assertEquals("flower_count_zero", empty.reason)
        assertEquals("花数为 0：请先定下花数，再排枝层。", empty.suggestion)
        assertEquals(1700000001004L, empty.nowMs)
    }

    @Test
    fun `negative flower count fails`() {
        val state = host.analyze(flowerCount = -2, branchSpacing = 100, diameter = 20, nowMs = 1700000001005L)
        assertTrue(state is StepState.Failed)
        val failed = state as StepState.Failed
        assertEquals("flower_count_negative", failed.reason)
        assertEquals(1700000001005L, failed.nowMs)
    }

    @Test
    fun `zero spacing lands in empty state`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 0, diameter = 20, nowMs = 1700000001006L)
        assertTrue(state is StepState.Empty)
        assertEquals("spacing_invalid", (state as StepState.Empty).reason)
    }

    @Test
    fun `negative spacing lands in empty state`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = -12, diameter = 20, nowMs = 1700000001007L)
        assertTrue(state is StepState.Empty)
        assertEquals("spacing_invalid", (state as StepState.Empty).reason)
    }

    @Test
    fun `spacing over twenty thousand fails`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 20001, diameter = 20, nowMs = 1700000001008L)
        assertTrue(state is StepState.Failed)
        assertEquals("spacing_overflow", (state as StepState.Failed).reason)
    }

    @Test
    fun `zero diameter lands in empty state`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 100, diameter = 0, nowMs = 1700000001009L)
        assertTrue(state is StepState.Empty)
        assertEquals("diameter_invalid", (state as StepState.Empty).reason)
    }

    @Test
    fun `sixty flowers stay ready sixty one degrade`() {
        val ready = host.analyze(flowerCount = 60, branchSpacing = 100, diameter = 20, nowMs = 1700000001010L)
        assertTrue(ready is StepState.Ready)
        val degraded = host.analyze(flowerCount = 61, branchSpacing = 100, diameter = 20, nowMs = 1700000001011L)
        assertTrue(degraded is StepState.Degraded)
        assertEquals("flowers_too_dense", (degraded as StepState.Degraded).reason)
    }

    @Test
    fun `remainder goes to last flower as leftover height`() {
        val state = host.analyze(flowerCount = 3, branchSpacing = 10, diameter = 20, nowMs = 1700000001012L)
        val model = (state as StepState.Ready).model
        assertEquals(3, model.layerHeight)
        assertEquals(1, model.remainder)
    }

    @Test
    fun `funnel tallies four states and reduce count with integer mean`() {
        val items = listOf(
            host.analyze(5, 100, 20, 1700000001013L),
            host.analyze(61, 100, 20, 1700000001014L),
            host.analyze(0, 100, 20, 1700000001015L),
            host.analyze(-1, 100, 20, 1700000001016L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.reduceCount)
        assertEquals(5, stats.averageLayer())
    }

    @Test
    fun `empty funnel reports zero mean and zero total`() {
        val stats = funnel.tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.averageLayer())
        assertEquals(0, stats.reduceCount)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val snapshot = BegoniastepStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["reduceCount"])
        assertEquals(0, snapshot["averageLayer"])
    }

    @Test
    fun `ready model echoes injected timestamp`() {
        val state = host.analyze(5, 100, 20, 1700000001017L)
        assertEquals(1700000001017L, (state as StepState.Ready).model.nowMs)
    }

    @Test
    fun `negative diameter lands in empty state`() {
        val state = host.analyze(flowerCount = 5, branchSpacing = 100, diameter = -9, nowMs = 1700000001018L)
        assertTrue(state is StepState.Empty)
        assertEquals("diameter_invalid", (state as StepState.Empty).reason)
    }

    @Test
    fun `two flowers split seven spacing with remainder one`() {
        val state = host.analyze(flowerCount = 2, branchSpacing = 7, diameter = 4, nowMs = 1700000001019L)
        val model = (state as StepState.Ready).model
        assertEquals(3, model.layerHeight)
        assertEquals(1, model.remainder)
        assertTrue(model.reduceNeeded)
    }

    @Test
    fun `ten flowers split one forty spacing evenly`() {
        val state = host.analyze(flowerCount = 10, branchSpacing = 140, diameter = 10, nowMs = 1700000001020L)
        val model = (state as StepState.Ready).model
        assertEquals(14, model.layerHeight)
        assertEquals(0, model.remainder)
        assertFalse(model.reduceNeeded)
    }
}
