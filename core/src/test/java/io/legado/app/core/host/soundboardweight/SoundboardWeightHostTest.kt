package io.legado.app.core.host.soundboardweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 琴器排序测试：两套权重切换、TopK 降序、逐条贡献分解与份额折算，边界 / 非法入参各有覆盖。
 * 归一化按本批最大值取比，最大值为 0 时归一值记零，避免除零后得 NaN。
 */
class SoundboardWeightHostTest {

    private val host = SoundboardWeightHost()

    private fun item(name: String, volume: Double, hours: Double) =
        SoundboardWeightItem(name, volume, hours)

    private fun model(items: List<SoundboardWeightItem>, mode: SoundboardWeightMode, k: Int) =
        SoundboardWeightModel(items, mode, k, 0L)

    private val sample = listOf(
        item("A", 1000.0, 20.0),
        item("B", 500.0, 40.0),
        item("C", 800.0, 10.0)
    )

    private fun statsOf(state: SoundboardWeightState): SoundboardWeightStats? = when (state) {
        is SoundboardWeightState.Ready -> state.stats
        is SoundboardWeightState.Degraded -> state.stats
        is SoundboardWeightState.Empty -> null
        is SoundboardWeightState.Failed -> null
    }

    @Test
    fun `均衡模式TopK按分降序并列保留原序`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 2)))!!
        assertEquals(listOf("A", "B"), stats.topNames)
        assertEquals(2, stats.kActual)
    }

    @Test
    fun `共鸣优先容积高者居首`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.RESONANCE_FIRST, 3)))!!
        assertEquals("A", stats.topNames.first())
        assertEquals(listOf("A", "B", "C"), stats.topNames)
    }

    @Test
    fun `逐条共鸣段与工时段分解齐备`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        val a = stats.entries.first { it.name == "A" }
        assertEquals(0.5, a.resonancePart, 1e-9)
        assertEquals(0.25, a.hoursPart, 1e-9)
        assertEquals(0.75, a.score, 1e-9)
        assertEquals(2.0 / 3.0, a.resonanceShareOfScore, 1e-9)
        assertEquals(1.0 / 3.0, a.hoursShareOfScore, 1e-9)
    }

    @Test
    fun `容积份额按本批总容积折算`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        val a = stats.entries.first { it.name == "A" }
        assertEquals(1000.0 / 2300.0, a.volumeShare, 1e-9)
        assertEquals(2300.0, stats.totalVolume, 1e-9)
    }

    @Test
    fun `工时份额按本批总工时折算`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        val b = stats.entries.first { it.name == "B" }
        assertEquals(40.0 / 70.0, b.hoursShare, 1e-9)
        assertEquals(70.0, stats.totalHours, 1e-9)
    }

    @Test
    fun `空序列走入空态`() {
        val state = host.resolve(model(emptyList(), SoundboardWeightMode.BALANCED, 3))
        assertTrue(state is SoundboardWeightState.Empty)
    }

    @Test
    fun `K非正失败码2`() {
        val state = host.resolve(model(sample, SoundboardWeightMode.BALANCED, 0))
        assertTrue(state is SoundboardWeightState.Failed)
        assertEquals(SoundboardWeightStats.CODE_INVALID_K, (state as SoundboardWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `非有限值失败码4`() {
        val bad = listOf(item("X", Double.NaN, 10.0))
        val state = host.resolve(model(bad, SoundboardWeightMode.BALANCED, 2))
        assertEquals(SoundboardWeightStats.CODE_NONFINITE, (state as SoundboardWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `负容积失败码3`() {
        val bad = listOf(item("X", -5.0, 10.0))
        val state = host.resolve(model(bad, SoundboardWeightMode.BALANCED, 2))
        assertEquals(SoundboardWeightStats.CODE_NEGATIVE, (state as SoundboardWeightState.Failed).stats.errorCode)
    }

    @Test
    fun `K超条目数走降级态且回传全量`() {
        val state = host.resolve(model(sample, SoundboardWeightMode.BALANCED, 10))
        assertTrue(state is SoundboardWeightState.Degraded)
        val stats = statsOf(state)!!
        assertEquals(3, stats.kActual)
        assertTrue(stats.kFullyCovered)
    }

    @Test
    fun `同批次两次排序结果一致幂等`() {
        val first = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))
        val second = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))
        assertEquals(first?.topNames, second?.topNames)
    }

    @Test
    fun `按名查名次未命中返回负一`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        assertEquals(1, host.rankOf(stats, "A"))
        assertEquals(-1, host.rankOf(stats, "不存在"))
    }

    @Test
    fun `按名次回查条目名越界返回空串`() {
        val stats = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        assertEquals("A", host.nameAtRank(stats, 1))
        assertEquals("", host.nameAtRank(stats, 99))
    }

    @Test
    fun `空统计快照全零`() {
        val snapshot = SoundboardWeightStats.Empty.snapshot()
        assertEquals(0, SoundboardWeightStats.Empty.entryCount)
        assertEquals(0, (snapshot["entryCount"] as Int))
        assertFalse(SoundboardWeightStats.Empty.kFullyCovered)
    }

    @Test
    fun `两套权重系数和恒为一`() {
        val balanced = statsOf(host.resolve(model(sample, SoundboardWeightMode.BALANCED, 3)))!!
        val resonance = statsOf(host.resolve(model(sample, SoundboardWeightMode.RESONANCE_FIRST, 3)))!!
        assertEquals(1.0, balanced.resonanceWeight + balanced.hoursWeight, 1e-9)
        assertEquals(1.0, resonance.resonanceWeight + resonance.hoursWeight, 1e-9)
        assertTrue(resonance.resonanceDominant)
    }
}
