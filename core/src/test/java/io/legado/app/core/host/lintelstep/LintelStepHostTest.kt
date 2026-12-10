package io.legado.app.core.host.lintelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 楣·材分八等单测：正常（落级 / 断面 / 计数）、边界（0 / 1 / 极大 / 等值归属）、
 * 非法（NaN / 负数）、幂等与空态六类齐，断言均为具体值。
 */
class LintelStepHostTest {

    private val host = LintelStepHost()
    private val funnel = LintelStepStatsFunnel()

    @Test
    fun `three requirements split into bands across the range`() {
        val state = host.grade(listOf(1.0, 5.0, 9.0), 1700000001000L)
        assertTrue(state is StepState.Ready)
        val model = (state as StepState.Ready).model
        assertEquals(listOf(0, 4, 7), model.assignments)
        assertEquals(3, model.requirements.size)
    }

    @Test
    fun `value exactly on middle boundary belongs to upper band`() {
        val state = host.grade(listOf(0.0, 3.0, 8.0), 1700000001001L)
        val model = (state as StepState.Ready).model
        assertEquals(3, model.assignments[1])
    }

    @Test
    fun `max requirement lands in top band inclusively`() {
        val state = host.grade(listOf(0.0, 3.0, 8.0), 1700000001002L)
        val model = (state as StepState.Ready).model
        assertEquals(7, model.assignments[2])
    }

    @Test
    fun `empty requirement list lands in empty state`() {
        val state = host.grade(emptyList(), 1700000001003L)
        assertTrue(state is StepState.Empty)
        val empty = state as StepState.Empty
        assertEquals("requirement_list_empty", empty.reason)
        assertEquals(1700000001003L, empty.nowMs)
    }

    @Test
    fun `uniform requirements degrade to single band`() {
        val state = host.grade(listOf(4.0, 4.0, 4.0), 1700000001004L)
        assertTrue(state is StepState.Degraded)
        val model = (state as StepState.Degraded).model
        assertEquals("uniform_requirement", state.reason)
        assertTrue(model.assignments.all { it == 0 })
    }

    @Test
    fun `NaN requirement fails with index`() {
        val state = host.grade(listOf(1.0, Double.NaN, 3.0), 1700000001005L)
        val failed = state as StepState.Failed
        assertEquals("requirement_nan", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `negative requirement fails with index`() {
        val state = host.grade(listOf(-2.0), 1700000001006L)
        val failed = state as StepState.Failed
        assertEquals("requirement_negative", failed.reason)
        assertEquals(0, failed.index)
    }

    @Test
    fun `huge requirements still split ready`() {
        val state = host.grade(listOf(1_000_000.0, 2_000_000.0, 3_000_000.0), 1700000001007L)
        assertTrue(state is StepState.Ready)
    }

    @Test
    fun `band counts sum equals sample total`() {
        val model = (host.grade(listOf(1.0, 5.0, 9.0), 1700000001008L) as StepState.Ready).model
        assertEquals(3, model.grades.sumOf { it.count })
    }

    @Test
    fun `highest requirement maps to first grade with widest section`() {
        val model = (host.grade(listOf(1.0, 5.0, 9.0), 1700000001009L) as StepState.Ready).model
        val top = model.grades.first { it.band == 7 }
        assertEquals(1, top.level)
        assertEquals(9.0, top.width, 1e-9)
        assertEquals(6.0, top.depth, 1e-9)
    }

    @Test
    fun `lowest requirement maps to eighth grade with narrowest section`() {
        val model = (host.grade(listOf(1.0, 5.0, 9.0), 1700000001010L) as StepState.Ready).model
        val bottom = model.grades.first { it.band == 0 }
        assertEquals(8, bottom.level)
        assertEquals(4.5, bottom.width, 1e-9)
        assertEquals(3.0, bottom.depth, 1e-9)
    }

    @Test
    fun `grading is idempotent for the same input`() {
        val input = listOf(1.0, 5.0, 9.0)
        val first = host.grade(input, 1700000001011L)
        val second = host.grade(input, 1700000001011L)
        assertEquals(first, second)
    }

    @Test
    fun `single uniform value degrades as uniform`() {
        val state = host.grade(listOf(6.0), 1700000001012L)
        assertTrue(state is StepState.Degraded)
        assertEquals("uniform_requirement", (state as StepState.Degraded).reason)
    }

    @Test
    fun `funnel tallies four states and uniform count`() {
        val items = listOf(
            host.grade(listOf(1.0, 5.0, 9.0), 1700000001013L),
            host.grade(listOf(4.0, 4.0), 1700000001014L),
            host.grade(emptyList(), 1700000001015L),
            host.grade(listOf(-1.0), 1700000001016L),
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
        val snapshot = LintelStepStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["uniformCount"])
    }
}
