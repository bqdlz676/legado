package io.legado.app.core.host.begoniaweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压重换算单测：正例（安全压深）/ 边界（五分之三安全线、纸厚截断）/
 * 非法（压深负、到底压穿、纸厚负）三类齐，断言均为具体值。
 */
class BegoniaweightHostTest {

    private val host = BegoniaweightHost()
    private val funnel = BegoniaweightStatsFunnel()

    @Test
    fun `shallow depth leaves relief inside safety line`() {
        val state = host.analyze(pressDepth = 30, paperThickness = 100, nowMs = 1700000002000L)
        assertTrue(state is WeightState.Ready)
        val model = (state as WeightState.Ready).model
        assertEquals(70, model.reliefHeight)
        assertEquals(60, model.suggestedDepth)
        assertFalse(model.punctured)
    }

    @Test
    fun `depth over three fifth line degrades and marks punctured`() {
        val state = host.analyze(pressDepth = 61, paperThickness = 100, nowMs = 1700000002001L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals(39, model.reliefHeight)
        assertEquals(60, model.suggestedDepth)
        assertTrue(model.punctured)
    }

    @Test
    fun `depth exactly on three fifth line stays ready`() {
        val state = host.analyze(pressDepth = 60, paperThickness = 100, nowMs = 1700000002002L)
        assertTrue(state is WeightState.Ready)
        val model = (state as WeightState.Ready).model
        assertEquals(40, model.reliefHeight)
        assertFalse(model.punctured)
    }

    @Test
    fun `thin paper truncates suggested depth by integer division`() {
        val state = host.analyze(pressDepth = 3, paperThickness = 5, nowMs = 1700000002003L)
        val model = (state as WeightState.Ready).model
        assertEquals(3, model.suggestedDepth)
        assertFalse(model.punctured)
        assertEquals(2, model.reliefHeight)
    }

    @Test
    fun `zero paper thickness lands in empty state`() {
        val state = host.analyze(pressDepth = 10, paperThickness = 0, nowMs = 1700000002004L)
        assertTrue(state is WeightState.Empty)
        val empty = state as WeightState.Empty
        assertEquals("paper_thickness_zero", empty.reason)
        assertEquals("纸厚为 0：请先量出纸厚，再定压深。", empty.suggestion)
        assertEquals(1700000002004L, empty.nowMs)
    }

    @Test
    fun `negative paper thickness fails`() {
        val state = host.analyze(pressDepth = 10, paperThickness = -4, nowMs = 1700000002005L)
        assertTrue(state is WeightState.Failed)
        assertEquals("paper_thickness_negative", (state as WeightState.Failed).reason)
    }

    @Test
    fun `negative press depth fails`() {
        val state = host.analyze(pressDepth = -1, paperThickness = 100, nowMs = 1700000002006L)
        assertTrue(state is WeightState.Failed)
        val failed = state as WeightState.Failed
        assertEquals("press_depth_negative", failed.reason)
        assertEquals(1700000002006L, failed.nowMs)
    }

    @Test
    fun `depth beyond thickness fails as pierced through`() {
        val state = host.analyze(pressDepth = 101, paperThickness = 100, nowMs = 1700000002007L)
        assertTrue(state is WeightState.Failed)
        assertEquals("pierced_through", (state as WeightState.Failed).reason)
    }

    @Test
    fun `depth equal to thickness leaves zero relief but degrades`() {
        val state = host.analyze(pressDepth = 100, paperThickness = 100, nowMs = 1700000002008L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals(0, model.reliefHeight)
        assertTrue(model.punctured)
    }

    @Test
    fun `seven millimetre paper suggests four millimetre depth`() {
        val state = host.analyze(pressDepth = 2, paperThickness = 7, nowMs = 1700000002009L)
        val model = (state as WeightState.Ready).model
        assertEquals(4, model.suggestedDepth)
        assertEquals(5, model.reliefHeight)
    }

    @Test
    fun `relief equals thickness minus depth`() {
        val state = host.analyze(pressDepth = 20, paperThickness = 50, nowMs = 1700000002010L)
        val model = (state as WeightState.Ready).model
        assertEquals(30, model.reliefHeight)
    }

    @Test
    fun `zero depth leaves full paper as relief`() {
        val state = host.analyze(pressDepth = 0, paperThickness = 10, nowMs = 1700000002011L)
        val model = (state as WeightState.Ready).model
        assertEquals(10, model.reliefHeight)
        assertEquals(6, model.suggestedDepth)
        assertFalse(model.punctured)
    }

    @Test
    fun `funnel tallies four states puncture count and integer mean`() {
        val items = listOf(
            host.analyze(30, 100, 1700000002012L),
            host.analyze(61, 100, 1700000002013L),
            host.analyze(10, 0, 1700000002014L),
            host.analyze(101, 100, 1700000002015L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.punctureCount)
        assertEquals(27, stats.averageRelief())
    }

    @Test
    fun `empty funnel reports zero mean and zero total`() {
        val stats = funnel.tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.averageRelief())
        assertEquals(0, stats.punctureCount)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val snapshot = BegoniaweightStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["punctureCount"])
        assertEquals(0, snapshot["averageRelief"])
    }

    @Test
    fun `ready model echoes injected timestamp`() {
        val state = host.analyze(30, 100, 1700000002016L)
        assertEquals(1700000002016L, (state as WeightState.Ready).model.nowMs)
    }

    @Test
    fun `forty depth on seventy five paper leaves thirty five relief`() {
        val state = host.analyze(pressDepth = 40, paperThickness = 75, nowMs = 1700000002017L)
        val model = (state as WeightState.Ready).model
        assertEquals(35, model.reliefHeight)
        assertEquals(45, model.suggestedDepth)
        assertFalse(model.punctured)
    }

    @Test
    fun `one millimetre paper suggests zero millimetre depth`() {
        val state = host.analyze(pressDepth = 0, paperThickness = 1, nowMs = 1700000002018L)
        val model = (state as WeightState.Ready).model
        assertEquals(0, model.suggestedDepth)
        assertEquals(1, model.reliefHeight)
        assertFalse(model.punctured)
    }

    @Test
    fun `twenty depth on forty paper leaves twenty relief`() {
        val state = host.analyze(pressDepth = 20, paperThickness = 40, nowMs = 1700000002019L)
        val model = (state as WeightState.Ready).model
        assertEquals(20, model.reliefHeight)
        assertEquals(24, model.suggestedDepth)
        assertFalse(model.punctured)
    }
}
