package io.legado.app.core.host.rodmarionetteweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 剧目排序测试：覆盖正常排序、TopK 截断、贡献分解、两套方案、非法入参与幂等。

class RodmarionetteWeightHostTest {

    private val host = RodmarionetteWeightHost()

    @Test
    fun `两项候选高分剧目排榜首`() {
        val low = ShowCandidate("low", 2, 20.0)
        val high = ShowCandidate("high", 8, 60.0)
        val result = host.rank(listOf(low, high), WeightSchemePreset.FLEXIBLE, 2)
        assertTrue(result.isValid)
        assertEquals("high", result.entries.first().id)
        assertEquals(1, result.entries.first().rank)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val a = ShowCandidate("a", 3, 30.0)
        val b = ShowCandidate("b", 5, 40.0)
        val c = ShowCandidate("c", 7, 50.0)
        val result = host.rank(listOf(a, b, c), WeightSchemePreset.FLEXIBLE, 1)
        assertEquals(1, result.entries.size)
        assertEquals("c", result.entries.first().id)
    }

    @Test
    fun `贡献分解两段段分可追溯`() {
        val low = ShowCandidate("low", 0, 0.0)
        val high = ShowCandidate("high", 10, 10.0)
        val result = host.rank(listOf(low, high), WeightSchemePreset.FLEXIBLE, 2)
        val top = result.entries.first()
        assertEquals(1.0, top.breakdown.freedomScore, 1e-9)
        assertEquals(1.0, top.breakdown.durationScore, 1e-9)
        assertEquals(1.0, top.breakdown.total, 1e-9)
    }

    @Test
    fun `灵活派总分按自由度零点六时长零点四加权`() {
        val low = ShowCandidate("low", 0, 10.0)
        val high = ShowCandidate("high", 10, 0.0)
        val result = host.rank(listOf(low, high), WeightSchemePreset.FLEXIBLE, 2)
        val top = result.entries.first()
        val expected = 0.6 * 1.0 + 0.4 * 0.0
        assertEquals(expected, top.breakdown.total, 1e-9)
    }

    @Test
    fun `时长派总分按时长零点六自由度零点四加权`() {
        val low = ShowCandidate("low", 10, 0.0)
        val high = ShowCandidate("high", 0, 10.0)
        val result = host.rank(listOf(low, high), WeightSchemePreset.DURATION, 2)
        val top = result.entries.first()
        val expected = 0.4 * 0.0 + 0.6 * 1.0
        assertEquals(expected, top.breakdown.total, 1e-9)
    }

    @Test
    fun `空候选清单判候选为空`() {
        val result = host.rank(emptyList(), WeightSchemePreset.FLEXIBLE, 2)
        assertEquals(RodmarionetteWeightCode.EMPTY_CANDIDATES, result.errorCode)
        assertTrue(result.entries.isEmpty())
    }

    @Test
    fun `K 小于一判非法 K`() {
        val candidate = ShowCandidate("a", 3, 30.0)
        val result = host.rank(listOf(candidate), WeightSchemePreset.FLEXIBLE, 0)
        assertEquals(RodmarionetteWeightCode.BAD_K, result.errorCode)
    }

    @Test
    fun `自由度为负进入非法条目并带原因`() {
        val bad = ShowCandidate("bad", -1, 30.0)
        val result = host.rank(listOf(bad), WeightSchemePreset.FLEXIBLE, 2)
        val entry = result.entries.first()
        assertFalse(entry.valid)
        assertTrue(entry.reason.isNotEmpty())
    }

    @Test
    fun `时长为负进入非法条目`() {
        val bad = ShowCandidate("bad", 3, -5.0)
        val result = host.rank(listOf(bad), WeightSchemePreset.FLEXIBLE, 2)
        assertFalse(result.entries.first().valid)
    }

    @Test
    fun `时长为 NaN 进入非法条目`() {
        val bad = ShowCandidate("bad", 3, Double.NaN)
        val result = host.rank(listOf(bad), WeightSchemePreset.FLEXIBLE, 2)
        assertFalse(result.entries.first().valid)
    }

    @Test
    fun `全部非法判非法候选`() {
        val bad = ShowCandidate("bad", -1, -5.0)
        val result = host.rank(listOf(bad), WeightSchemePreset.FLEXIBLE, 2)
        assertEquals(RodmarionetteWeightCode.INVALID_CANDIDATE, result.errorCode)
    }

    @Test
    fun `同一批候选重复排序顺序一致`() {
        val list = listOf(
            ShowCandidate("a", 3, 30.0),
            ShowCandidate("b", 5, 40.0),
            ShowCandidate("c", 7, 50.0)
        )
        val first = host.rank(list, WeightSchemePreset.FLEXIBLE, 3)
        val second = host.rank(list, WeightSchemePreset.FLEXIBLE, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun `同总分并列按剧目名升序兜底`() {
        val b = ShowCandidate("b", 5, 40.0)
        val a = ShowCandidate("a", 5, 40.0)
        val result = host.rank(listOf(b, a), WeightSchemePreset.FLEXIBLE, 2)
        assertEquals("a", result.entries.first().id)
    }

    @Test
    fun `单条候选两段段分取中性零点五`() {
        val only = ShowCandidate("only", 5, 40.0)
        val result = host.rank(listOf(only), WeightSchemePreset.FLEXIBLE, 1)
        val breakdown = result.entries.first().breakdown
        assertEquals(0.5, breakdown.freedomScore, 1e-9)
        assertEquals(0.5, breakdown.durationScore, 1e-9)
    }

    @Test
    fun `方案名查无此名回退灵活派`() {
        val scheme = WeightSchemePreset.byName("不存在的方案")
        assertEquals(WeightSchemePreset.FLEXIBLE.name, scheme.name)
    }

    @Test
    fun `非法条目段分占位为零`() {
        val bad = ShowCandidate("bad", -1, -5.0)
        val result = host.rank(listOf(bad), WeightSchemePreset.FLEXIBLE, 2)
        val breakdown = result.entries.first().breakdown
        assertEquals(0.0, breakdown.total, 1e-9)
        assertEquals(0, result.entries.first().rank)
    }

    @Test
    fun `topK one sits on lower bound and stays valid`() {
        val a = ShowCandidate("a", 3, 30.0)
        val b = ShowCandidate("b", 5, 40.0)
        val result = host.rank(listOf(a, b), WeightSchemePreset.FLEXIBLE, 1)
        assertEquals(RodmarionetteWeightCode.OK, result.errorCode)
        assertEquals(1, result.entries.size)
    }

    @Test
    fun `segment label thresholds stay middle at equality`() {
        assertEquals("中", host.segmentLabel(RodmarionetteWeightAnchor.SEG_LOW))
        assertEquals("中", host.segmentLabel(RodmarionetteWeightAnchor.SEG_HIGH))
    }
}
