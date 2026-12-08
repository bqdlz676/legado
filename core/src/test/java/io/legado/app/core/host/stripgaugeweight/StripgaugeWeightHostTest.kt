package io.legado.app.core.host.stripgaugeweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序验收：打分排序、贡献分解、两套方案、非法与空态、幂等。 */
class StripgaugeWeightHostTest {

    private val host = StripgaugeWeightHost()
    private val statsHost = StripgaugeWeightStatsHost(host)

    private fun sample() = listOf(
        GaugeEntry("e1", "大席", 30000.0, 120.0),
        GaugeEntry("e2", "中席", 20000.0, 60.0),
        GaugeEntry("e3", "小席", 10000.0, 30.0)
    )

    @Test
    fun `正常批次排序有效`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(StripgaugeWeightConst.CODE_OK, r.code)
        assertEquals(3, r.validCount)
    }

    @Test
    fun `两套方案权重和均为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
        assertEquals(1.0, WeightScheme.AREA_FIRST.weightSum(), 1e-9)
    }

    @Test
    fun `面积优先方案头名给大面积席品`() {
        val r = host.rank(sample(), WeightScheme.AREA_FIRST, 1)
        assertEquals("e1", r.topK.first().id)
    }

    @Test
    fun `TopK 条数等于给定 K`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun `占比落在零到一闭区间`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        for (e in r.entries) {
            assertTrue(e.areaShare in 0.0..1.0)
            assertTrue(e.timeShare in 0.0..1.0)
        }
    }

    @Test
    fun `两项贡献之和等于总分`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        for (e in r.entries) {
            assertEquals(e.totalScore, e.areaContrib + e.timeContrib, 1e-9)
        }
    }

    @Test
    fun `空批次返回空态错误码`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(StripgaugeWeightConst.CODE_EMPTY, r.code)
        assertTrue(r.entries.isEmpty())
    }

    @Test
    fun `全部非法返回全非法错误码`() {
        val bad = listOf(GaugeEntry("x", "坏席", -1.0, 10.0))
        val r = host.rank(bad, WeightScheme.BALANCED, 3)
        assertEquals(StripgaugeWeightConst.CODE_ALL_INVALID, r.code)
    }

    @Test
    fun `NaN 条目被剔除并计数`() {
        val mixed = sample() + GaugeEntry("e9", "NaN席", Double.NaN, 10.0)
        val r = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(3, r.validCount)
        assertEquals(1, r.invalidCount)
    }

    @Test
    fun `负面积条目被剔除`() {
        val mixed = sample() + GaugeEntry("e8", "负席", -500.0, 10.0)
        val r = host.rank(mixed, WeightScheme.BALANCED, 5)
        assertEquals(1, r.invalidCount)
    }

    @Test
    fun `同批次两次排序一致幂等`() {
        val a = host.rank(sample(), WeightScheme.BALANCED, 3)
        val b = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(a.entries.map { it.id }, b.entries.map { it.id })
    }

    @Test
    fun `同分按 id 升序兜底`() {
        val ties = listOf(
            GaugeEntry("b", "乙", 100.0, 10.0),
            GaugeEntry("a", "甲", 100.0, 10.0)
        )
        val r = host.rank(ties, WeightScheme.BALANCED, 2)
        assertEquals("a", r.entries.first().id)
    }

    @Test
    fun `K 超过有效条数截断到全部`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 99)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `同值样本归一取中性零点五`() {
        val same = listOf(
            GaugeEntry("a", "甲", 100.0, 10.0),
            GaugeEntry("b", "乙", 100.0, 10.0)
        )
        val r = host.rank(same, WeightScheme.BALANCED, 2)
        assertEquals(StripgaugeWeightConst.NEUTRAL_SHARE, r.entries.first().areaShare, 1e-9)
        assertEquals(StripgaugeWeightConst.NEUTRAL_SHARE, r.entries.first().timeShare, 1e-9)
    }

    @Test
    fun `工时越短工时占比越高`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 3)
        val byId = r.entries.associateBy { it.id }
        assertTrue(byId.getValue("e3").timeShare > byId.getValue("e1").timeShare)
    }

    @Test
    fun `统计汇总条数与 TopK 条数一致`() {
        val r = host.rank(sample(), WeightScheme.BALANCED, 2)
        val s = statsHost.summarize(r)
        assertEquals(3, s.entryCount)
        assertEquals(2, s.topKCount)
    }

    @Test
    fun `两套方案对比给出各自头名`() {
        val c = statsHost.compareSchemes(sample())
        assertEquals("e2", c.balancedTopId)
        assertEquals("e1", c.areaFirstTopId)
        assertTrue(c.topChanged)
    }

    @Test
    fun `单件样本排序不报错`() {
        val one = listOf(GaugeEntry("only", "独席", 1000.0, 20.0))
        val r = host.rank(one, WeightScheme.AREA_FIRST, 1)
        assertFalse(r.entries.isEmpty())
        assertEquals("only", r.topK.first().id)
    }
}
