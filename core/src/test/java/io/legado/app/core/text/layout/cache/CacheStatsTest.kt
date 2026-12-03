package io.legado.app.core.text.layout.cache

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 统计计数单测：命中 / 未命中 / 逐出 / 条目数 / 占行数与操作序列逐项一致。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class CacheStatsTest {

    /** ⑪ 按一段插入、命中、未命中、逐出序列回放，快照五口径与独立复算一致。 */
    @Test
    fun `stats match operation sequence`() {
        val stats = CacheStats()

        stats.recordHit()
        stats.recordHit()
        stats.recordMiss()
        stats.recordInsert(8)
        stats.recordInsert(5)
        stats.recordEvict(lines = 8)
        stats.recordEvictBatch(listOf(EvictedEntry(PageRef(0, 1), lines = 5)))

        val snap = stats.snapshot()
        assertEquals(2, snap.hits)
        assertEquals(1, snap.misses)
        assertEquals(2, snap.evictions)
        assertEquals(0, snap.entries)
        assertEquals(0, snap.estimatedLines)
    }

    /** 整表复位：条目数与占行数直接对账，命中 / 未命中 / 逐出累计不被清零。 */
    @Test
    fun `reset reconciles entries and lines without touching counters`() {
        val stats = CacheStats()
        stats.recordHit()
        stats.recordInsert(12)
        stats.reset(entries = 3, estimatedLines = 20)

        val snap = stats.snapshot()
        assertEquals(1, snap.hits)
        assertEquals(3, snap.entries)
        assertEquals(20, snap.estimatedLines)
    }
}
