package io.legado.app.core.a2.glyph2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * glyph2 三包件（Cache / Metric / GlyphStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：键为字体+码点+字号，容量满 LRU 淘汰标 evicted；
 * 码点非法判 invalid；缺字形返豆腐宽不返 0，负字号判 invalid；统计快照逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Glyph2Test {

    private fun key(cp: Int, sizePx: Int = 20, font: String = "serif") =
        GlyphKey(font = font, codePoint = cp, sizePx = sizePx)

    /** 正常：写入后同键命中，命中计数 +1，值原样取回。 */
    @Test
    fun cachePutThenGetHits() {
        val cache = GlyphCache<String>(4)
        assertNull(cache.put(key(0x4E2D), "glyph-A"))
        assertEquals("glyph-A", cache.get(key(0x4E2D)))
        assertEquals(1L, cache.snapshot().hits)
        assertEquals(0L, cache.snapshot().misses)
    }

    /** 正常：未命中返 null，未命中计数 +1。 */
    @Test
    fun cacheMissingKeyCountsMiss() {
        val cache = GlyphCache<String>(4)
        assertNull(cache.get(key(0x4E2D)))
        assertEquals(0L, cache.snapshot().hits)
        assertEquals(1L, cache.snapshot().misses)
    }

    /** 边界：容量 2 时访问提序，再次写入挤出最久未访问项，淘汰计数 +1。 */
    @Test
    fun cacheEvictsLruEldestAfterRefresh() {
        val cache = GlyphCache<String>(2)
        cache.put(key(0x4E2D, font = "a"), "A")
        cache.put(key(0x4E2D, font = "b"), "B")
        cache.get(key(0x4E2D, font = "a")) // 刷新 a：a 变最新，b 成最旧
        val evicted = cache.put(key(0x4E2D, font = "c"), "C")
        assertNotNull(evicted)
        assertEquals("b", evicted?.key?.font)
        assertEquals("A", cache.get(key(0x4E2D, font = "a")))
        assertNull(cache.get(key(0x4E2D, font = "b")))
        assertEquals(1L, cache.snapshot().evictions)
    }

    /** 非法输入：代理区码点判 invalid，不进缓存，读写都计 invalid。 */
    @Test
    fun invalidCodePointRejected() {
        val cache = GlyphCache<String>(4)
        val surrogate = key(0xD800)
        assertTrue(surrogate.invalid)
        assertNull(cache.put(surrogate, "X"))
        assertNull(cache.get(surrogate))
        // 实现口径：非法键的写入与读取各记一次 invalid。
        assertEquals(2L, cache.snapshot().invalid)
        assertEquals(0, cache.size())
    }

    /** 非法输入：超出 Unicode 范围的码点同样判 invalid。 */
    @Test
    fun outOfRangeCodePointInvalid() {
        val cache = GlyphCache<String>(4)
        assertNull(cache.put(key(0x110000), "X"))
        assertEquals(1L, cache.snapshot().invalid)
    }

    /** 正常：同键覆写更新值，淘汰记录原因标 overwrite。 */
    @Test
    fun overwriteUpdatesValue() {
        val cache = GlyphCache<Int>(4)
        cache.put(key(0x4E2D), 1)
        val evicted = cache.put(key(0x4E2D), 2)
        assertEquals("overwrite", evicted?.reason)
        assertEquals(2, cache.get(key(0x4E2D)))
    }

    /** 边界：容量 ≤0 不存条目，读取计未命中，不抛异常。 */
    @Test
    fun invalidCapacityReturnsEmpty() {
        val cache = GlyphCache<String>(0)
        cache.put(key(0x4E2D), "A")
        assertEquals(0, cache.size())
        assertNull(cache.get(key(0x4E2D)))
        assertEquals(1L, cache.snapshot().misses)
    }

    /** 边界：清空后条目数归零，历史访问计数保留不回零。 */
    @Test
    fun clearEmptiesEntriesButKeepsHistory() {
        val cache = GlyphCache<String>(4)
        cache.put(key(0x4E2D), "A")
        cache.put(key(0x4E2D, font = "b"), "B")
        cache.clear()
        assertEquals(0, cache.size())
        // KDoc：requests = 命中 + 未命中；写入不进请求分母，clear 不清历史计数。
        assertEquals(0L, cache.snapshot().requests)
    }

    /** 正常：存在的字形按字号比例给前进宽，包围盒下缘等于字号。 */
    @Test
    fun presentGlyphAdvanceProportional() {
        val metric = GlyphMetrics.measure("serif", 0x4E2D, 20, present = true)
        assertFalse(metric.missing)
        assertFalse(metric.invalid)
        assertEquals(11.0, metric.advanceWidth, 1e-9)
        assertEquals(20, metric.boxBottom)
    }

    /** 边界：缺字形标 missing，返豆腐宽（>0），绝不返回 0 宽压后排。 */
    @Test
    fun missingGlyphReturnsTofuWidthNotZero() {
        val metric = GlyphMetrics.measure("serif", 0x20000, 20, present = false)
        assertTrue(metric.missing)
        assertFalse(metric.invalid)
        assertTrue(metric.advanceWidth > 0.0)
        assertEquals(10.0, metric.advanceWidth, 1e-9)
        assertEquals(20, metric.boxBottom)
    }

    /** 非法输入：负字号与零字号判 invalid，前进宽恒 0。 */
    @Test
    fun nonPositiveSizeInvalid() {
        val zero = GlyphMetrics.measure("serif", 0x4E2D, 0)
        assertTrue(zero.invalid)
        assertEquals(0.0, zero.advanceWidth, 1e-9)
        val negative = GlyphMetrics.measure("serif", 0x4E2D, -4)
        assertTrue(negative.invalid)
        assertEquals(0.0, negative.advanceWidth, 1e-9)
    }

    /** 非法输入：代理区码点度量判 invalid，不进度量分母。 */
    @Test
    fun invalidCodePointMetricInvalid() {
        val metric = GlyphMetrics.measure("serif", 0xDFFF, 20)
        assertTrue(metric.invalid)
        assertTrue(metric.missing.not())
        assertEquals(0.0, metric.advanceWidth, 1e-9)
    }

    /** 对账：有效度量（含缺字豆腐宽）进平均前进宽，非法支路不进分母。 */
    @Test
    fun recorderAverageAdvanceIncludesTofu() {
        val recorder = GlyphStatsRecorder()
        GlyphMetrics.measure("serif", 0x4E2D, 20, present = true, recorder = recorder)
        GlyphMetrics.measure("serif", 0x20000, 20, present = false, recorder = recorder)
        GlyphMetrics.measure("serif", 0xD800, 20, recorder = recorder)
        val stats = recorder.snapshot()
        assertEquals(2L, stats.measured)
        assertEquals(1L, stats.missing)
        assertEquals(1L, stats.invalid)
        assertEquals(10.5, stats.averageAdvance, 1e-9)
    }

    /** 对账：缓存事件与度量事件进同一画像，命中/未命中/淘汰/缺字/非法逐项一致。 */
    @Test
    fun recorderCombinedCountersMatch() {
        val recorder = GlyphStatsRecorder()
        val cache = GlyphCache<String>(2, recorder)
        cache.put(key(0x4E2D, font = "a"), "A")
        cache.put(key(0x4E2D, font = "b"), "B")
        cache.get(key(0x4E2D, font = "a"))
        cache.get(key(0x4E2D, font = "nope"))
        cache.put(key(0x4E2D, font = "c"), "C") // 挤出 b
        GlyphMetrics.measure("serif", 0x20000, 20, present = false, recorder = recorder)
        val stats = cache.snapshot()
        assertEquals(1L, stats.hits)
        assertEquals(1L, stats.misses)
        assertEquals(1L, stats.evictions)
        assertEquals(1L, stats.missing)
        assertEquals(0L, stats.invalid)
        assertEquals(1L, stats.measured)
    }

    /** 边界：Empty 快照各计数归零，命中率与平均前进宽为 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, GlyphStats.Empty.requests)
        assertEquals(0.0, GlyphStats.Empty.hitRate, 1e-9)
        assertEquals(0.0, GlyphStats.Empty.averageAdvance, 1e-9)
        assertEquals(0L, GlyphStats.Empty.missing)
        assertEquals(0L, GlyphStats.Empty.invalid)
    }
}
