package io.legado.app.core.host.tautweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：两套方案正例、TopK 截断、贡献分解、0/极大/NaN/越界边界、
 * 非法入参、并列归属、幂等、空态逐类覆盖。
 */
class TautWeightHostTest {

    private val nowMs = 1_733_680_000_000L

    private fun host() = TautWeightHost()

    private fun item(id: String, elasticity: Double, wear: Double) =
        DrumHitItem(id, elasticity, wear)

    @Test
    fun `均衡方案弹性高者排在前面`() {
        val items = listOf(item("a", 90.0, 50.0), item("b", 60.0, 50.0))
        val state = host().rank(items, WeightScheme.BALANCED, 2, nowMs)
        val entries = (state as TautWeightState.Ready).entries
        assertEquals("a", entries[0].item.id)
    }

    @Test
    fun `省皮方案低耗皮条目排序上升`() {
        // X 高弹性高耗皮，Y 低弹性低耗皮；均衡下 X 靠前，省皮优先下 Y 反超。
        val x = item("x", 95.0, 30.0)
        val y = item("y", 55.0, 0.0)
        val balanced = host().rank(listOf(x, y), WeightScheme.BALANCED, 2, nowMs)
        assertEquals("x", (balanced as TautWeightState.Ready).entries[0].item.id)
        val saver = host().rank(listOf(x, y), WeightScheme.HIDE_SAVER, 2, nowMs)
        assertEquals("y", (saver as TautWeightState.Ready).entries[0].item.id)
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val items = listOf(
            item("a", 80.0, 20.0),
            item("b", 70.0, 30.0),
            item("c", 60.0, 40.0),
            item("d", 50.0, 50.0)
        )
        val state = host().rank(items, WeightScheme.BALANCED, 2, nowMs)
        assertEquals(2, (state as TautWeightState.Ready).entries.size)
    }

    @Test
    fun `每条贡献占比两段之和约为一`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        val state = host().rank(items, WeightScheme.BALANCED, 2, nowMs)
        val entries = (state as TautWeightState.Ready).entries
        entries.forEach {
            assertEquals(1.0, it.elasticityShare + it.wearShare, 1e-9)
        }
    }

    @Test
    fun `非零条目弹性段占比为正`() {
        val items = listOf(item("a", 80.0, 20.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        val entry = (state as TautWeightState.Ready).entries[0]
        assertTrue(entry.elasticityShare > 0.0)
    }

    @Test
    fun `同一批条目两套方案复合分不同`() {
        val items = listOf(item("a", 80.0, 20.0))
        val balanced = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        val saver = host().rank(items, WeightScheme.HIDE_SAVER, 1, nowMs)
        val b = (balanced as TautWeightState.Ready).entries[0].compositeScore
        val s = (saver as TautWeightState.Ready).entries[0].compositeScore
        assertTrue(b != s)
    }

    @Test
    fun `空条目列表落 Empty`() {
        val state = host().rank(emptyList(), WeightScheme.BALANCED, 3, nowMs)
        assertTrue(state is TautWeightState.Empty)
    }

    @Test
    fun `含 NaN 条目落非有限错误码`() {
        val items = listOf(item("a", Double.NaN, 20.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        assertEquals(WeightErrorCode.NOT_FINITE, (state as TautWeightState.Failed).code)
    }

    @Test
    fun `分数超一百落越界错误码`() {
        val items = listOf(item("a", 120.0, 20.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        assertEquals(WeightErrorCode.OUT_OF_RANGE, (state as TautWeightState.Failed).code)
    }

    @Test
    fun `负耗皮落越界错误码`() {
        val items = listOf(item("a", 80.0, -5.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        assertEquals(WeightErrorCode.OUT_OF_RANGE, (state as TautWeightState.Failed).code)
    }

    @Test
    fun `并列复合分按 id 升序归属`() {
        val items = listOf(item("b", 50.0, 50.0), item("a", 50.0, 50.0))
        val state = host().rank(items, WeightScheme.BALANCED, 2, nowMs)
        val entries = (state as TautWeightState.Ready).entries
        assertEquals("a", entries[0].item.id)
        assertEquals("b", entries[1].item.id)
    }

    @Test
    fun `同一批条目两次排序名次一致幂等`() {
        val h = host()
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        val first = h.rank(items, WeightScheme.BALANCED, 2, nowMs)
        val second = h.rank(items, WeightScheme.BALANCED, 2, nowMs)
        val f = (first as TautWeightState.Ready).entries.map { it.item.id }
        val s = (second as TautWeightState.Ready).entries.map { it.item.id }
        assertEquals(f, s)
    }

    @Test
    fun `K 大于条目数落 Degraded 并返回全部`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        val state = host().rank(items, WeightScheme.BALANCED, 10, nowMs)
        assertTrue(state is TautWeightState.Degraded)
        assertEquals(2, (state as TautWeightState.Degraded).entries.size)
    }

    @Test
    fun `复合分为零条目占比记零不除零`() {
        val items = listOf(item("a", 0.0, 100.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        val entry = (state as TautWeightState.Ready).entries[0]
        assertEquals(0.0, entry.elasticityShare, 1e-12)
        assertEquals(0.0, entry.wearShare, 1e-12)
    }

    @Test
    fun `初始统计为空态`() {
        assertEquals(TautWeightStats.Empty, host().snapshot())
    }

    @Test
    fun `非正 TopK 落错误码`() {
        val items = listOf(item("a", 80.0, 20.0))
        val state = host().rank(items, WeightScheme.BALANCED, 0, nowMs)
        assertEquals(WeightErrorCode.BAD_TOP_K, (state as TautWeightState.Failed).code)
    }
}
