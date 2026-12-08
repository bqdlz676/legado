package io.legado.app.core.host.glazeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试层：排序名次、贡献分解、两套权重切换、非法入参与空态兜底逐条断言。

class GlazeWeightHostTest {

    private val host = GlazeWeightHost()

    private fun sampleEntries(): List<GlazeWeightEntry> = listOf(
        GlazeWeightEntry("A", 0.8, 90.0, 10),
        GlazeWeightEntry("B", 0.6, 70.0, 20),
        GlazeWeightEntry("C", 0.9, 60.0, 5)
    )

    @Test
    fun `合法条目排序返回 Ready`() {
        val state = host.evaluate(sampleEntries(), 3)
        assertTrue(state is GlazeWeightState.Ready)
        assertEquals(3, (state as GlazeWeightState.Ready).stats.entryCount)
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val state = host.evaluate(sampleEntries(), 2)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals(2, stats.rows.size)
    }

    @Test
    fun `均衡方案下榜首为 B`() {
        val state = host.evaluate(sampleEntries(), 3, GlazeWeightScheme.DUAL_BALANCED)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals("B", stats.rows[0].batchId)
    }

    @Test
    fun `单条双权重分数可复算`() {
        val state = host.evaluate(sampleEntries(), 3, GlazeWeightScheme.DUAL_BALANCED)
        val stats = (state as GlazeWeightState.Ready).stats
        val rowA = stats.rows.first { it.batchId == "A" }
        val expected = 10 * (0.5 * 0.8 + 0.5 * 0.9)
        assertEquals(expected, rowA.score, 1e-9)
    }

    @Test
    fun `各行占比之和回到百分制`() {
        val state = host.evaluate(sampleEntries(), 3)
        val stats = (state as GlazeWeightState.Ready).stats
        val sum = stats.rows.sumOf { it.totalShare }
        assertTrue(sum >= 99.9 && sum <= 100.1)
    }

    @Test
    fun `成品优先方案切换后分数按新权重重算`() {
        val state = host.evaluate(sampleEntries(), 3, GlazeWeightScheme.DUAL_YIELD_HEAVY)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals(GlazeWeightScheme.DUAL_YIELD_HEAVY.label, stats.schemeLabel)
        val rowA = stats.rows.first { it.batchId == "A" }
        val expected = 10 * (0.7 * 0.8 + 0.3 * 0.9)
        assertEquals(expected, rowA.score, 1e-9)
    }

    @Test
    fun `空条目列表归入 Empty`() {
        val state = host.evaluate(emptyList(), 3)
        assertTrue(state is GlazeWeightState.Empty)
    }

    @Test
    fun `TopK 小于 1 回传 BAD_TOPK`() {
        val state = host.evaluate(sampleEntries(), 0)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_TOPK, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `成品率越界回传 BAD_YIELD`() {
        val bad = listOf(GlazeWeightEntry("X", 1.5, 80.0, 10))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_YIELD, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `成品率为 NaN 回传 BAD_YIELD`() {
        val bad = listOf(GlazeWeightEntry("X", Double.NaN, 80.0, 10))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_YIELD, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `釉面等级越界回传 BAD_GRADE`() {
        val bad = listOf(GlazeWeightEntry("X", 0.8, 120.0, 10))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_GRADE, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `釉面等级为 NaN 回传 BAD_GRADE`() {
        val bad = listOf(GlazeWeightEntry("X", 0.8, Double.NaN, 10))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_GRADE, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `件数为负回传 BAD_COUNT`() {
        val bad = listOf(GlazeWeightEntry("X", 0.8, 80.0, -1))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_COUNT, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `批次号为空回传 BAD_ID`() {
        val bad = listOf(GlazeWeightEntry("  ", 0.8, 80.0, 10))
        val state = host.evaluate(bad, 3)
        assertTrue(state is GlazeWeightState.Failed)
        assertEquals(GlazeWeightCode.BAD_ID, (state as GlazeWeightState.Failed).code)
    }

    @Test
    fun `分数并列按批次号升序兜底`() {
        val tied = listOf(
            GlazeWeightEntry("x", 0.5, 50.0, 10),
            GlazeWeightEntry("a", 0.5, 50.0, 10)
        )
        val state = host.evaluate(tied, 2)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals("a", stats.rows[0].batchId)
        assertEquals("x", stats.rows[1].batchId)
    }

    @Test
    fun `全零条目占比记零且不除零崩溃`() {
        val zeros = listOf(
            GlazeWeightEntry("Z1", 0.0, 0.0, 0),
            GlazeWeightEntry("Z2", 0.0, 0.0, 0)
        )
        val state = host.evaluate(zeros, 2)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals(0.0, stats.totalScore, 1e-9)
        assertEquals(2, stats.zeroScoreCount)
        assertTrue(stats.rows.all { it.totalShare == 0.0 })
    }

    @Test
    fun `同一批条目两次排序快照同值幂等`() {
        val first = host.evaluate(sampleEntries(), 3)
        val second = host.evaluate(sampleEntries(), 3)
        assertEquals(
            (first as GlazeWeightState.Ready).stats,
            (second as GlazeWeightState.Ready).stats
        )
    }

    @Test
    fun `重复批次号降级提示且计数对齐`() {
        val dup = listOf(
            GlazeWeightEntry("A", 0.8, 90.0, 10),
            GlazeWeightEntry("A", 0.7, 80.0, 8)
        )
        val state = host.evaluate(dup, 2)
        assertTrue(state is GlazeWeightState.Degraded)
        val stats = (state as GlazeWeightState.Degraded).stats
        assertEquals(1, stats.duplicateIdCount)
    }

    @Test
    fun `榜首唯一领先标记可判定`() {
        val state = host.evaluate(sampleEntries(), 3)
        val stats = (state as GlazeWeightState.Ready).stats
        assertTrue(stats.leaderUnique)
    }

    @Test
    fun `成色三档计数极差领先差与平均件数回查`() {
        val state = host.evaluate(sampleEntries(), 3)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals(1, stats.primeCount)
        assertEquals(2, stats.passCount)
        assertEquals(0, stats.reworkCount)
        assertEquals(9.25, stats.scoreSpread, 1e-9)
        assertEquals(4.5, stats.leaderGap, 1e-9)
        assertEquals(35.0 / 3.0, stats.averageCount, 1e-9)
        assertEquals(220.0 / 3.0, stats.averageGrade, 1e-6)
    }

    @Test
    fun `两段贡献占比互补均衡成色标签回查`() {
        val state = host.evaluate(sampleEntries(), 3)
        val stats = (state as GlazeWeightState.Ready).stats
        assertEquals(12.25, stats.yieldGrandContrib, 1e-9)
        assertEquals(13.0, stats.gradeGrandContrib, 1e-9)
        assertEquals(48.5149, stats.yieldGrandShare, 1e-3)
        assertEquals(51.4851, stats.gradeGrandShare, 1e-3)
        assertTrue(stats.balancedContrib)
        assertTrue(!stats.concentrated)
        assertEquals("优质", stats.rows.first { it.batchId == "A" }.tierLabel)
        assertEquals("合格", stats.rows.first { it.batchId == "B" }.tierLabel)
    }
}
