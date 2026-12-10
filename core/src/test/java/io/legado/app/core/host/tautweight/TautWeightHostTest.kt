package io.legado.app.core.host.tautweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        // 取两段不等的条目：elasticity=80、100−wear=60（wear=40），换权重后总分才会不同；
        // 若两段相等（如 wear=20 → 100−wear=80），权重换比例总和不变，两方案分数相同。
        val items = listOf(item("a", 80.0, 40.0))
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

    // 区间闭端：弹性 100.0、耗皮 0.0 恰在 [0,100] 界限上，不越界，校验 OK 落 Ready。
    @Test
    fun `弹性耗皮闭端合法落 Ready`() {
        val items = listOf(item("ok", 100.0, 0.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        assertEquals(WeightErrorCode.OK, host().validateDetail(items.first()))
        assertTrue(state is TautWeightState.Ready)
    }

    // 紧邻弹性上界外第一值：100.01 > ScoreRange.MAX=100.0，越出闭区间，落越界。
    @Test
    fun `紧邻弹性上界外落越界错误码`() {
        val items = listOf(item("over", 100.01, 20.0))
        val state = host().rank(items, WeightScheme.BALANCED, 1, nowMs)
        assertEquals(WeightErrorCode.OUT_OF_RANGE, (state as TautWeightState.Failed).code)
    }

    // 紧邻弹性下界外第一值：-0.01 < ScoreRange.MIN=0.0，越出闭区间，落越界。
    @Test
    fun `紧邻弹性下界外落越界错误码`() {
        val items = listOf(item("under", -0.01, 20.0))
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

    @Test
    fun `中位数主路径偶数平均与空列表兜底`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0), item("c", 50.0, 50.0))
        assertEquals(60.0, host().medianScore(items, WeightScheme.BALANCED), 1e-9)
        val two = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        assertEquals(70.0, host().medianScore(two, WeightScheme.BALANCED), 1e-9)
        assertEquals(0.0, host().medianScore(emptyList(), WeightScheme.BALANCED), 1e-9)
    }

    @Test
    fun `方案榜首与名次条数`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        assertEquals("a", host().schemeLeader(items, WeightScheme.BALANCED))
        assertEquals(2, host().rankCount(items, WeightScheme.BALANCED))
        assertEquals(null, host().schemeLeader(emptyList(), WeightScheme.BALANCED))
    }

    @Test
    fun `逐条校验错误码落码`() {
        assertEquals(WeightErrorCode.OK, host().validateDetail(item("a", 80.0, 20.0)))
        assertEquals(WeightErrorCode.NOT_FINITE, host().validateDetail(item("n", Double.NaN, 20.0)))
        assertEquals(WeightErrorCode.OUT_OF_RANGE, host().validateDetail(item("o", 120.0, 20.0)))
    }

    @Test
    fun `省皮当量与注记文案`() {
        assertEquals(80.0, host().saveWearOf(item("a", 80.0, 20.0)), 1e-9)
        val entries = host().schemeEntries(listOf(item("a", 80.0, 20.0)), WeightScheme.BALANCED)
        val note = host().explain(entries.first())
        assertTrue(note.contains("弹性占比") && note.contains("省皮占比"))
        assertEquals(1, host().explainAll(entries).size)
    }

    @Test
    fun `名次表截断与全量取用`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0), item("c", 50.0, 50.0))
        val entries = host().schemeEntries(items, WeightScheme.BALANCED)
        assertEquals(3, entries.size)
        assertEquals(2, host().topKEntries(entries, 2).size)
        assertEquals("a", host().topEntry(entries)!!.item.id)
    }

    @Test
    fun `双方案对照成对返回`() {
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        val compare = host().compareSchemes(items, nowMs)
        assertEquals(2, compare.size)
        val pair = host().schemePair(items)
        assertEquals(2, pair.size())
        assertEquals("a", pair.balanced.first().item.id)
        assertEquals("a", pair.saverLeader())
        assertEquals("a" to "a", host().leaders(items))
        assertEquals("a", host().balancedLeader(items))
        assertEquals("a", host().saverLeader(items))
    }

    @Test
    fun `方案目录数量标签与对侧`() {
        assertEquals(2, host().schemeCount())
        assertEquals(listOf("均衡", "省皮优先"), host().schemeLabels())
        assertEquals("均衡", host().schemeLabel(WeightScheme.BALANCED))
        assertEquals(WeightScheme.HIDE_SAVER, host().oppositeScheme(WeightScheme.BALANCED))
    }

    @Test
    fun `模型区间刻度与方案自检`() {
        assertEquals(100.0, ScoreScale.clamp(120.0), 1e-9)
        assertEquals(0.0, ScoreScale.clamp(-5.0), 1e-9)
        assertEquals(50.0, ScoreScale.clamp(50.0), 1e-9)
        assertTrue(ScoreScale.inRange(50.0))
        assertFalse(ScoreScale.inRange(120.0))
        assertEquals("0–100", ScoreScale.rangeLabel())
        assertEquals(2, WeightCatalog.count())
        assertEquals(2, WeightCatalog.all().size)
        assertTrue(WeightScheme.BALANCED.isNormalized())
        assertEquals(1.0, WeightScheme.HIDE_SAVER.weightSum(), 1e-9)
    }

    @Test
    fun `条目自校验与省皮当量模型口径`() {
        val ok = item("a", 80.0, 20.0)
        assertTrue(ok.inRange())
        assertEquals(80.0, ok.saveWear(), 1e-9)
        assertTrue(ok.describe().contains("弹性"))
        assertFalse(item("o", 120.0, 20.0).inRange())
    }

    @Test
    fun `条目扩展占比合计与榜首注记`() {
        val entry = RankedEntry(item("a", 80.0, 20.0), 1, 80.0, 40.0, 40.0, 0.5, 0.5)
        assertEquals(1.0, entry.shareSum(), 1e-9)
        assertTrue(entry.isTopRank())
        assertEquals("第 1 名", entry.rankNote())
    }

    @Test
    fun `统计快照调用桶与占比`() {
        val h = host()
        val items = listOf(item("a", 80.0, 20.0), item("b", 60.0, 40.0))
        h.rank(items, WeightScheme.BALANCED, 2, nowMs)
        val snap = h.snapshot()
        assertEquals(1, snap.lists)
        assertEquals(2, snap.returned)
        assertEquals(1, snap.schemeTotal())
        assertEquals(1.0, snap.balancedShare(), 1e-9)
        assertEquals(0.0, snap.saverShare(), 1e-9)
        assertEquals(2.0, snap.averageReturned(), 1e-9)
        assertEquals(0.0, snap.rejectRate(), 1e-9)
        assertEquals(1, snap.totalCalls())
        assertFalse(snap.isEmpty())
        assertTrue(snap.hasBalanced())
        assertFalse(snap.hasSaver())
        assertTrue(snap.lastTopKPositive())
        assertEquals("均衡", snap.lastSchemeOrEmpty())
        assertTrue(snap.lastSchemeIsBalanced())
    }

    @Test
    fun `空统计快照各指标回落零值`() {
        val empty = TautWeightStats.Empty
        assertTrue(empty.isEmpty())
        assertEquals(0, empty.totalCalls())
        assertEquals(0.0, empty.rejectRate(), 1e-9)
        assertEquals(0.0, empty.saverShare(), 1e-9)
        assertEquals(0.0, empty.balancedShare(), 1e-9)
        assertEquals(0.0, empty.averageReturned(), 1e-9)
        assertFalse(empty.hasBalanced())
        assertFalse(empty.hasSaver())
    }
}
