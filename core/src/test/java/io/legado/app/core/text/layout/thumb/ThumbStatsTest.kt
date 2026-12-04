package io.legado.app.core.text.layout.thumb

import io.legado.app.core.text.layout.thumb.BandKind.BLANK
import io.legado.app.core.text.layout.thumb.BandKind.BODY
import io.legado.app.core.text.layout.thumb.BandKind.HEADING
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 缩略统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：四类标记次数、各档位生成数、条带总数、缓存键去重条数。
 */
class ThumbStatsTest {

    @Test
    fun `统计口径与逐笔输入一致`() {
        val stats = ThumbStats()

        // 规格：1 非法、1 钳制。
        stats.recordSpec(ThumbSpec.of(0, 50, 200, 100))
        stats.recordSpec(ThumbSpec.of(1, 1, 1000, 1000))

        // 档位：STRIPE×2、BLOCK×1、DETAIL×1。
        stats.recordTier(ThumbTierPlanner.tierOf(12))
        stats.recordTier(ThumbTierPlanner.tierOf(20))
        stats.recordTier(ThumbTierPlanner.tierOf(60))
        stats.recordTier(ThumbTierPlanner.tierOf(120))

        // 条带：普通 3 带、合并 2 带、空 0 带。
        val normal = StructBands.bands(
            listOf(LayoutBlock(HEADING, 100), LayoutBlock(BODY, 300), LayoutBlock(BLANK, 100)),
            targetH = 100,
        )
        val merged = StructBands.bands((1..5).map { LayoutBlock(BODY, 100) }, targetH = 2)
        val empty = StructBands.bands(emptyList(), targetH = 100)
        stats.recordBands(normal)
        stats.recordBands(merged)
        stats.recordBands(empty)

        // 键：两条去重，重复一次；null（非法）不入集合。
        val k1 = CacheKey.key("page-1", ThumbTier.STRIPE, 24, 32, "s1")
        val k2 = CacheKey.key("page-2", ThumbTier.BLOCK, 96, 128, "s1")
        stats.recordKey(k1)
        stats.recordKey(k2)
        stats.recordKey(k1)
        stats.recordKey(null)

        val snap = stats.snapshot()
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.merged)
        assertEquals(1, snap.empty)
        assertEquals(2, snap.stripe)
        assertEquals(1, snap.block)
        assertEquals(1, snap.detail)
        assertEquals(5, snap.bandTotal)
        assertEquals(2, snap.uniqueKeys)
    }
}
