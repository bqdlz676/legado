package io.legado.app.core.host.layout2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * layout2 三包件（Measure / Cache2 / LayoutStatsRecorder）纯 JVM 单测。
 *
 * 三线口径：正常走查（现算→命中→回填）；边界（容量 0、零记录命中率）；
 * 非法（负宽脏输入、空缓存读取）。断言回源生产件 KDoc：命中标 hit、负宽判 invalid
 * 不入缓存、LRU 淘汰序列可回放、容量 ≤0 退化为不缓存。
 */
class Layout2Test {

    /** 正常：首次现算并回填，回执标未命中。 */
    @Test
    fun `fresh measure computes and returns height`() {
        val measure = Measure()
        val result = measure.measure(320) { w -> w / 2 }
        assertEquals(160, result.height)
        assertFalse(result.hit)
        assertFalse(result.invalid)
    }

    /** 正常：同宽二次测量命中缓存，计算块只调一次。 */
    @Test
    fun `repeated width hits cache and block runs once`() {
        val measure = Measure()
        var calls = 0
        measure.measure(320) { w -> calls++; w / 2 }
        val cached = measure.measure(320) { w -> calls++; w / 2 }
        assertTrue(cached.hit)
        assertEquals(160, cached.height)
        assertEquals(1, calls)
    }

    /** 非法：负宽判 invalid，高度 0，计算块不被调用。 */
    @Test
    fun `negative width is invalid and skips compute`() {
        val measure = Measure()
        var calls = 0
        val result = measure.measure(-1) { w -> calls++; w }
        assertTrue(result.invalid)
        assertEquals(0, result.height)
        assertFalse(result.hit)
        assertEquals(0, calls)
    }

    /** 正常：不同宽度各自独立映射，互不串值。 */
    @Test
    fun `distinct widths keep independent mappings`() {
        val measure = Measure()
        assertEquals(100, measure.measure(200) { w -> w / 2 }.height)
        assertEquals(60, measure.measure(120) { w -> w / 2 }.height)
        assertTrue(measure.measure(200) { w -> w }.hit)
        assertTrue(measure.measure(120) { w -> w }.hit)
    }

    /** 边界：缓存上限 ≤0 退化为不缓存，每次仍现算且不标命中。 */
    @Test
    fun `zero capacity measure still computes without hit`() {
        val measure = Measure(maxEntries = 0)
        assertTrue(measure.invalid)
        val first = measure.measure(300) { it / 3 }
        val second = measure.measure(300) { it / 3 }
        assertEquals(100, first.height)
        assertEquals(100, second.height)
        assertFalse(second.hit)
    }

    /** 正常：Cache2 写入后读回原值。 */
    @Test
    fun `cache put get roundtrip`() {
        val cache = Cache2<String, Int>(capacity = 4)
        assertNull(cache.put("a", 1))
        assertEquals(1, cache.get("a"))
        assertEquals(1, cache.size())
    }

    /** 正常：超容量淘汰最久未用键，淘汰序列按发生顺序可回放。 */
    @Test
    fun `cache evicts eldest beyond capacity and replays sequence`() {
        val cache = Cache2<String, Int>(capacity = 3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)
        cache.put("d", 4)
        assertNull(cache.get("a"))
        assertEquals(2, cache.get("b"))
        assertEquals(3, cache.get("c"))
        assertEquals(listOf("a"), cache.evictionSequence())
    }

    /** 边界：容量 0 判 invalid，读恒 null、写不落库、持条数 0。 */
    @Test
    fun `zero capacity cache does not store anything`() {
        val cache = Cache2<String, Int>(capacity = 0)
        assertTrue(cache.invalid)
        assertNull(cache.put("x", 9))
        assertNull(cache.get("x"))
        assertEquals(0, cache.size())
    }

    /** 正常：命中刷新访问序，刚读过的键在淘汰时被保留。 */
    @Test
    fun `recently hit key survives eviction`() {
        val cache = Cache2<String, Int>(capacity = 3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)
        cache.get("a")
        cache.put("d", 4)
        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
        assertEquals(listOf("b"), cache.evictionSequence())
    }

    /** 对账：统计器登记命中、脏输入、淘汰支路，快照与逐条登记一致。 */
    @Test
    fun `stats recorder matches branches`() {
        val recorder = LayoutStatsRecorder()
        recorder.recordMeasure(hit = false, invalid = false)
        recorder.recordMeasure(hit = true, invalid = false)
        recorder.recordMeasure(hit = false, invalid = true)
        recorder.recordEvicted()
        val stats = recorder.snapshot()
        assertEquals(3L, stats.measureCount)
        assertEquals(1L, stats.hitCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.evictedCount)
        assertEquals(1.0 / 3.0, stats.hitRate, 1.0e-12)
    }

    /** 边界：零记录快照命中率 0.0，不触发除零。 */
    @Test
    fun `empty recorder snapshot has zero hit rate`() {
        val stats = LayoutStatsRecorder().snapshot()
        assertEquals(0L, stats.measureCount)
        assertEquals(0.0, stats.hitRate, 1.0e-12)
    }

    /** 对账：Empty 基线五项归零，且与实测快照不是同一对象。 */
    @Test
    fun `empty stats baseline is zero and distinct`() {
        val recorder = LayoutStatsRecorder()
        recorder.recordMeasure(hit = true, invalid = false)
        val stats = recorder.snapshot()
        assertFalse(LayoutStats.Empty === stats)
        assertEquals(0L, LayoutStats.Empty.measureCount)
        assertEquals(0L, LayoutStats.Empty.hitCount)
        assertEquals(0.0, LayoutStats.Empty.hitRate, 1.0e-12)
    }

    /** 小容量测量缓存超上限踢最久未用宽。 */
    @Test
    fun `small measure cache evicts eldest beyond capacity`() {
        val measure = Measure(maxEntries = 2)
        measure.measure(1) { it * 10 }
        measure.measure(2) { it * 10 }
        measure.measure(3) { it * 10 }
        val recheck = measure.measure(1) { it * 10 }
        assertFalse(recheck.hit)
    }

    /** 缓存淘汰后持条数不超容量。 */
    @Test
    fun `cache size stays within capacity after eviction`() {
        val cache = Cache2<String, Int>(capacity = 3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)
        cache.put("d", 4)
        assertEquals(3, cache.size())
    }

    /** 全部命中时命中率为一。 */
    @Test
    fun `all hits yield full hit rate`() {
        val recorder = LayoutStatsRecorder()
        recorder.recordMeasure(hit = true, invalid = false)
        recorder.recordMeasure(hit = true, invalid = false)
        assertEquals(1.0, recorder.snapshot().hitRate, 1.0e-12)
    }

    /** 全部未命中时命中率回落零。 */
    @Test
    fun `all misses yield zero hit rate`() {
        val recorder = LayoutStatsRecorder()
        recorder.recordMeasure(hit = false, invalid = false)
        recorder.recordMeasure(hit = false, invalid = false)
        assertEquals(0.0, recorder.snapshot().hitRate, 1.0e-12)
    }

    /** 负宽重复送入仍判 invalid，不回填缓存标命中。 */
    @Test
    fun `negative width never lands in cache`() {
        val measure = Measure()
        measure.measure(-1) { it }
        val second = measure.measure(-1) { it }
        assertTrue(second.invalid)
        assertFalse(second.hit)
    }

    /** 写入超容量时 put 返回本次被淘汰的键。 */
    @Test
    fun `put returns evicted eldest key`() {
        val cache = Cache2<String, Int>(capacity = 3)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)
        assertEquals("a", cache.put("d", 4))
    }

    /** 测量缓存命中刷新访问序，刚访问的宽在超限时保留。 */
    @Test
    fun `measure hit refreshes lru order`() {
        val measure = Measure(maxEntries = 2)
        measure.measure(1) { it * 10 }
        measure.measure(2) { it * 10 }
        measure.measure(1) { it * 10 }
        measure.measure(3) { it * 10 }
        assertTrue(measure.measure(1) { it * 10 }.hit)
    }

    /** 零宽为合法测量输入，不入 invalid 支路。 */
    @Test
    fun `zero width is valid input`() {
        val measure = Measure()
        val result = measure.measure(0) { 0 }
        assertFalse(result.invalid)
    }
}
