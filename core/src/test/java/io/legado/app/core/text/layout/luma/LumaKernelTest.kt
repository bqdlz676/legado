package io.legado.app.core.text.layout.luma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灰度自洽内核单测：直方图钳制 / 桶数回落 / 空输入、分位夹制 / 稀疏插值、端点保护钳制 /
 * 跨度回落、映射钳幅单调 / 退化返原值、统计对账。纯 JVM 夹具，只用 org.junit 与 kotlin 标准库。
 *
 * 断言回源生产件口径；每条用例标注改坏哪条规则会让它红。
 */
class LumaKernelTest {

    /** 健康书页：40 个纸底样本（230..245）+ 10 个墨色样本（30..55）。 */
    private val healthy: List<Int> = buildList {
        repeat(40) { add(230 + it % 16) }
        repeat(10) { add(30 + it % 26) }
    }

    /** ①样本亮度越界钳制标 clamped：负值落 0、超 255 落 255，样本不丢弃。 */
    @Test
    fun `越界亮度钳到 0 与 255 并标 clamped`() {
        val hist = Histogram.build(listOf(-10, 0, 128, 255, 300), 64)
        assertTrue(hist.clamped)
        assertFalse(hist.empty)
        assertEquals(5, hist.total)
        assertEquals(64, hist.bins)
        assertTrue(hist.counts[0] >= 1)
        assertTrue(hist.counts[hist.counts.lastIndex] >= 1)
    }

    /** ②bins 越界判 invalid 并回落默认 64 桶；上下越界各一例。 */
    @Test
    fun `bins 越界判 invalid 回落 64`() {
        val low = Histogram.build(listOf(100, 120), 0)
        assertTrue(low.invalid)
        assertEquals(Histogram.DEFAULT_BINS, low.bins)
        assertEquals(Histogram.DEFAULT_BINS, low.counts.size)
        val high = Histogram.build(listOf(100, 120), 300)
        assertTrue(high.invalid)
        assertEquals(Histogram.DEFAULT_BINS, high.bins)
    }

    /** ③空输入判 empty：total 为 0、计数数组为空。 */
    @Test
    fun `空输入判 empty`() {
        val hist = Histogram.build(emptyList(), 64)
        assertTrue(hist.empty)
        assertEquals(0, hist.total)
        assertEquals(0, hist.counts.size)
        val p = Percentile.pct(hist, 0.5)
        assertTrue(p.empty)
        assertEquals(null, p.level)
    }

    /** ④分位点落在拉伸端点之间：同分布上中位亮度不低于下端点、不高于上端点。 */
    @Test
    fun `中位分位介于上下端点之间`() {
        val hist = Histogram.build(healthy, 64)
        val ends = StretchEnds.ends(hist, lowPct = 0.1, highPct = 0.9, floorLum = 16, ceilLum = 239)
        val median = requireNotNull(Percentile.pct(hist, 0.5).level) { "中位亮度应在场" }
        assertTrue(ends.low <= median)
        assertTrue(median <= ends.high)
    }

    /** ⑤p 越界钳制标 clamped：负 p 夹 0、超 1 夹 1，返回亮度非空且在幅内。 */
    @Test
    fun `分位参数越界钳制标 clamped`() {
        val hist = Histogram.build(healthy, 64)
        val lo = Percentile.pct(hist, -0.3)
        val hi = Percentile.pct(hist, 1.4)
        assertTrue(lo.clamped)
        assertTrue(hi.clamped)
        val loLevel = requireNotNull(lo.level) { "低分位亮度应在场" }
        val hiLevel = requireNotNull(hi.level) { "高分位亮度应在场" }
        assertTrue(loLevel in 0..255)
        assertTrue(hiLevel in 0..255)
    }

    /** ⑥跳空桶超上限标 sparse：两端成簇、中间大段空桶，插值跨隙超 4。 */
    @Test
    fun `跳空桶超上限标 sparse`() {
        val gapFixture = buildList {
            repeat(9) { add(5) }
            repeat(11) { add(252) }
        }
        val hist = Histogram.build(gapFixture, 64)
        val p = Percentile.pct(hist, 0.5)
        assertTrue(p.sparse)
        val pLevel = requireNotNull(p.level) { "分位亮度应在场" }
        assertTrue(pLevel in 0..255)
    }

    /** ⑦端点被保护边界钳制标 clamped：上端点超 ceilLum 压回边界。 */
    @Test
    fun `端点被 floor ceil 钳制标 clamped`() {
        val bright = buildList {
            repeat(30) { add(230 + it % 16) }
            repeat(10) { add(50) }
        }
        val hist = Histogram.build(bright, 64)
        val ends = StretchEnds.ends(hist, lowPct = 0.15, highPct = 0.85, floorLum = 40, ceilLum = 220)
        assertTrue(ends.clamped)
        assertFalse(ends.invalid)
        assertEquals(220, ends.high)
        assertTrue(ends.low >= 40)
    }

    /** ⑧端点跨度过小判 invalid 回落默认端点：全同亮度页两端重合。 */
    @Test
    fun `端点跨度过小判 invalid 回落默认`() {
        val flat = List(20) { 128 }
        val hist = Histogram.build(flat, 64)
        val ends = StretchEnds.ends(hist, lowPct = 0.1, highPct = 0.9, floorLum = 16, ceilLum = 239)
        assertTrue(ends.invalid)
        assertEquals(16, ends.low)
        assertEquals(239, ends.high)
        assertEquals(239 - 16, ends.span)
    }

    /** ⑨映射输出钳 0..255 且单调：样本递增时输出不降，两端触幅。 */
    @Test
    fun `映射输出钳幅且单调`() {
        val ends = StretchEnds.ends(healthyHist(), lowPct = 0.1, highPct = 0.9, floorLum = 16, ceilLum = 239)
        var prev = -1
        for (sample in 0..255 step 16) {
            val out = LumaMap.map(ends, sample).value
            assertTrue(out in 0..255)
            assertTrue(out >= prev)
            prev = out
        }
        assertEquals(0, LumaMap.map(ends, 0).value)
        assertEquals(255, LumaMap.map(ends, 255).value)
    }

    /** ⑩端点相同判 degenerate 返原值：不除零、不压成端点。 */
    @Test
    fun `端点相同判 degenerate 返原值`() {
        val degenerate = StretchEnds(
            low = 128, high = 128, span = 0,
            empty = false, invalid = false, clamped = false, sparse = false,
        )
        val out = LumaMap.map(degenerate, 60)
        assertTrue(out.degenerate)
        assertEquals(60, out.value)
        assertEquals(128, LumaMap.map(degenerate, 128).value)
    }

    /** ⑪统计与输入一致：记录一轮链路后快照各口径对齐夹具。 */
    @Test
    fun `统计快照与输入一致`() {
        val hist = Histogram.build(healthy, 64)
        val medianResult = Percentile.pct(hist, 0.5)
        val ends = StretchEnds.ends(hist, lowPct = 0.1, highPct = 0.9, floorLum = 16, ceilLum = 239)
        val medianLevel = requireNotNull(medianResult.level) { "快照中位亮度应在场" }
        val mapped = LumaMap.map(ends, medianLevel)
        val stats = LumaStats()
        stats.recordHistogram(hist)
        stats.recordPercentile(medianResult)
        stats.recordEnds(ends)
        stats.recordMapped(mapped)
        stats.setMedian(medianLevel, mapped.value)
        val snap = stats.snapshot()
        assertEquals(64, snap.bins)
        assertEquals(ends.low, snap.low)
        assertEquals(ends.high, snap.high)
        assertEquals(ends.span, snap.span)
        assertEquals(medianResult.level, snap.median)
        assertEquals(mapped.value, snap.mappedMedian)
        assertEquals(0, snap.emptyCount)
        assertEquals(0, snap.invalidCount)
        // 夹具为墨 / 纸双峰分布，桶间存在超长空桶，按稀疏口径分位查询与端点两处各记一次 sparse。
        assertEquals(2, snap.sparseCount)
        assertEquals(0, snap.degenerateCount)
    }

    /** 健康夹具复用：⑨需要一组合法端点。 */
    private fun healthyHist(): Histogram = Histogram.build(healthy, 64)
}
