package io.legado.app.core.host.orchisstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰纹分级单测：正常（三级落级）、边界（空 / 单值 / 极大 / 等值边界）、
 * 非法（NaN / 负数 / 级数越界）、幂等与空态六类齐，断言均为具体值。
 */
class OrchisStepHostTest {

    private val host = OrchisStepHost()
    private val funnel = OrchisStepStatsFunnel()

    @Test
    fun `three densities split into three levels one each`() {
        val state = host.grade(listOf(0.0, 5.0, 10.0), 3, 1700000002000L)
        assertTrue(state is StepState.Ready)
        val model = (state as StepState.Ready).model
        assertEquals(listOf(0, 1, 2), model.assignments)
        assertEquals(3, model.bands.size)
        assertEquals(1, model.bands[0].count)
        assertEquals(1, model.bands[1].count)
        assertEquals(1, model.bands[2].count)
    }

    @Test
    fun `value exactly on middle boundary belongs to upper band`() {
        val state = host.grade(listOf(0.0, 2.0, 4.0), 2, 1700000002001L)
        val model = (state as StepState.Ready).model
        assertEquals(listOf(0, 1, 1), model.assignments)
    }

    @Test
    fun `max density lands in top band inclusively`() {
        val state = host.grade(listOf(0.0, 4.0), 2, 1700000002002L)
        val model = (state as StepState.Ready).model
        assertEquals(1, model.assignments[1])
        assertEquals(4.0, model.bands[1].upper, 1e-9)
    }

    @Test
    fun `empty density list lands in empty state`() {
        val state = host.grade(emptyList(), 3, 1700000002003L)
        assertTrue(state is StepState.Empty)
        assertEquals("density_list_empty", (state as StepState.Empty).reason)
    }

    @Test
    fun `uniform density degrades to single band`() {
        val state = host.grade(listOf(7.0, 7.0, 7.0), 3, 1700000002004L)
        assertTrue(state is StepState.Degraded)
        val model = (state as StepState.Degraded).model
        assertEquals("uniform_density", state.reason)
        assertEquals(1, model.bands.size)
        assertEquals(3, model.bands[0].count)
        assertEquals(listOf(0, 0, 0), model.assignments)
    }

    @Test
    fun `NaN density fails with index`() {
        val state = host.grade(listOf(1.0, Double.NaN), 3, 1700000002005L)
        assertTrue(state is StepState.Failed)
        val failed = state as StepState.Failed
        assertEquals("density_nan", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `negative density fails with index`() {
        val state = host.grade(listOf(-2.0), 3, 1700000002006L)
        val failed = state as StepState.Failed
        assertEquals("density_negative", failed.reason)
        assertEquals(0, failed.index)
    }

    @Test
    fun `level count below two fails`() {
        val state = host.grade(listOf(1.0, 2.0), 1, 1700000002007L)
        assertTrue(state is StepState.Failed)
        assertEquals("level_count_too_small", (state as StepState.Failed).reason)
    }

    @Test
    fun `level count above twelve fails`() {
        val state = host.grade(listOf(1.0, 2.0), 13, 1700000002008L)
        assertEquals("level_count_overflow", (state as StepState.Failed).reason)
    }

    @Test
    fun `huge densities still split ready`() {
        val state = host.grade(listOf(1000000.0, 2000000.0), 2, 1700000002009L)
        assertTrue(state is StepState.Ready)
    }

    @Test
    fun `band counts sum equals sample total`() {
        val state = host.grade(listOf(0.0, 2.5, 5.0, 7.5, 10.0), 3, 1700000002010L)
        val model = (state as StepState.Ready).model
        val sum = model.bands.sumOf { it.count }
        assertEquals(model.assignments.size, sum)
        assertEquals(5, sum)
    }

    @Test
    fun `grading is idempotent for the same input`() {
        val densities = listOf(0.0, 2.5, 5.0, 7.5, 10.0)
        val first = host.grade(densities, 3, 1700000002011L)
        val second = host.grade(densities, 3, 1700000002011L)
        assertEquals(first, second)
    }

    @Test
    fun `funnel tallies four states and uniform count`() {
        val items = listOf(
            host.grade(listOf(0.0, 5.0, 10.0), 3, 1700000002012L),
            host.grade(listOf(7.0, 7.0), 3, 1700000002013L),
            host.grade(emptyList(), 3, 1700000002014L),
            host.grade(listOf(Double.NaN), 3, 1700000002015L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.uniformCount)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = OrchisStepStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["uniformCount"])
    }

    @Test
    fun `single non uniform value degrades as uniform`() {
        val state = host.grade(listOf(4.25), 2, 1700000002016L)
        assertTrue(state is StepState.Degraded)
        assertEquals("uniform_density", (state as StepState.Degraded).reason)
    }
}
