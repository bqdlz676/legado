package io.legado.app.core.host.pulleyweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖正例、两套口径切换、TopK、贡献分解、同分次序、
 * 空态、非法入参、零宽归一、幂等与边界值。
 */
class PulleyweightHostTest {

    private fun readyOf(state: PulleyweightState): PulleyweightResult {
        assertTrue("应为 Ready", state is PulleyweightState.Ready)
        return (state as PulleyweightState.Ready).result
    }

    private fun failedCodeOf(state: PulleyweightState): PulleyweightCode {
        assertTrue("应为 Failed", state is PulleyweightState.Failed)
        return (state as PulleyweightState.Failed).code
    }

    private fun item(id: String, output: Double, effort: Double) =
        PulleyweightItem(id = id, outputL = output, effort = effort)

    @Test
    fun `出水量高的井位排在前面`() {
        val items = listOf(item("a", 10.0, 0.5), item("b", 20.0, 0.5))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        assertEquals("b", result.top[0].id)
        assertEquals("a", result.top[1].id)
    }

    @Test
    fun `出水量优先口径下高分项落在首位`() {
        val items = listOf(item("a", 100.0, 1.0), item("b", 10.0, 0.0))
        val spec = PulleyweightSpec(items, 2, PulleyweightMode.OutputFirst)
        val result = readyOf(PulleyweightHost.rank(spec))
        assertEquals("a", result.top[0].id)
    }

    @Test
    fun `省力优先口径下低耗力项反超`() {
        val items = listOf(item("a", 100.0, 1.0), item("b", 10.0, 0.0))
        val spec = PulleyweightSpec(items, 2, PulleyweightMode.EffortFirst)
        val result = readyOf(PulleyweightHost.rank(spec))
        assertEquals("b", result.top[0].id)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val items = listOf(
            item("a", 10.0, 0.5),
            item("b", 20.0, 0.5),
            item("c", 30.0, 0.5),
            item("d", 40.0, 0.5)
        )
        val result = readyOf(PulleyweightHost.rank(items, 2))
        assertEquals(2, result.top.size)
        assertEquals(4, result.all.size)
    }

    @Test
    fun `两路贡献分解之和等于总分`() {
        val items = listOf(item("a", 12.0, 0.4), item("b", 18.0, 0.9))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        for (entry in result.all) {
            val sum = entry.outputContribution + entry.effortContribution
            assertEquals(entry.score, sum, 1e-9)
        }
    }

    @Test
    fun `同分按 id 字典序升序`() {
        val items = listOf(item("b", 10.0, 0.5), item("a", 10.0, 0.5))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        assertEquals("a", result.top[0].id)
        assertEquals("b", result.top[1].id)
    }

    @Test
    fun `空批次落 Empty 态`() {
        val state = PulleyweightHost.rank(emptyList(), 3)
        assertTrue(state is PulleyweightState.Empty)
    }

    @Test
    fun `topK 非正归 TopKInvalid`() {
        val items = listOf(item("a", 10.0, 0.5))
        val state = PulleyweightHost.rank(items, 0)
        assertEquals(PulleyweightCode.TopKInvalid, failedCodeOf(state))
    }

    @Test
    fun `负出水量归 ItemInvalid`() {
        val items = listOf(item("a", -1.0, 0.5))
        assertEquals(PulleyweightCode.ItemInvalid, failedCodeOf(PulleyweightHost.rank(items, 1)))
    }

    @Test
    fun `NaN 耗力归 NaNInput`() {
        val items = listOf(item("a", 10.0, Double.NaN))
        assertEquals(PulleyweightCode.NaNInput, failedCodeOf(PulleyweightHost.rank(items, 1)))
    }

    @Test
    fun `单条目零宽区间不除零且 Ready`() {
        val items = listOf(item("a", 7.0, 0.3))
        val result = readyOf(PulleyweightHost.rank(items, 1))
        assertEquals(1, result.top.size)
        assertTrue(result.top[0].score >= 0.0)
    }

    @Test
    fun `两次排序顺序一致幂等`() {
        val items = listOf(item("a", 10.0, 0.5), item("b", 20.0, 0.2), item("c", 15.0, 0.8))
        val first = readyOf(PulleyweightHost.rank(items, 3)).all.map { it.id }
        val second = readyOf(PulleyweightHost.rank(items, 3)).all.map { it.id }
        assertEquals(first, second)
    }

    @Test
    fun `全场同值归一落中点`() {
        val items = listOf(item("a", 10.0, 0.5), item("b", 10.0, 0.5))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        assertEquals(0.5, result.all[0].outputNorm, 1e-9)
        assertEquals(0.5, result.all[0].effortAdvantageNorm, 1e-9)
    }

    @Test
    fun `最大出水量归一为 1`() {
        val items = listOf(item("a", 10.0, 0.5), item("b", 30.0, 0.5))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        val max = result.all.first { it.id == "b" }
        assertEquals(1.0, max.outputNorm, 1e-9)
    }

    @Test
    fun `最低耗力省力优势归一为 1`() {
        val items = listOf(item("a", 10.0, 0.9), item("b", 20.0, 0.1))
        val result = readyOf(PulleyweightHost.rank(items, 2))
        val lowEffort = result.all.first { it.id == "b" }
        assertEquals(1.0, lowEffort.effortAdvantageNorm, 1e-9)
    }

    @Test
    fun `统计件空档与快照一致`() {
        val stats = PulleyweightStats.Empty
        assertEquals(0, stats.ranked)
        assertEquals(stats, stats.snapshot())
    }
}
