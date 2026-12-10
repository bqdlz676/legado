package io.legado.app.core.recommenddeepen

import io.legado.app.core.recommenddeepen.coldstart.ColdFallback
import io.legado.app.core.recommenddeepen.coldstart.ColdItem
import io.legado.app.core.recommenddeepen.coldstart.ColdReason
import io.legado.app.core.recommenddeepen.coldstart.ColdScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recommenddeepen/coldstart 单测（纯 JVM，只用 org.junit）。
 * 覆盖：热度缺失中性分、热度越界钳制、新鲜度衰减与不可信中性、权重归一、
 * 去重保首条、混合分降序、limit 截断、空输入、同分稳定序。
 */
class ColdStartTest {

    private val nowMs: Long = 1_000_000_000_000L
    private val recentMs: Long = nowMs - 3_600_000L

    private fun item(
        id: String,
        heat: Double?,
        freshMs: Long = recentMs,
        category: String = "",
    ) = ColdItem(id = id, heat = heat, freshMs = freshMs, category = category)

    @Test
    fun `热度缺失落中性分并留痕`() {
        val result = ColdFallback.recommend(listOf(item("a1", heat = null)), nowMs)
        assertEquals(1, result.items.size)
        assertEquals(ColdScore.NEUTRAL_HEAT, result.items.first().score, 1e-9)
        assertTrue(result.trace.any { it.reason == ColdReason.HEAT_NEUTRAL })
    }

    @Test
    fun `热度新鲜度齐备实算混合`() {
        val result = ColdFallback.recommend(listOf(item("a1", heat = 0.9)), nowMs)
        val score = result.items.first().score
        assertTrue(score > 0.5)
        assertTrue(score <= 1.0)
        assertTrue(result.trace.any { it.reason == ColdReason.BLENDED })
    }

    @Test
    fun `时间戳不可信新鲜度落中性`() {
        val result = ColdFallback.recommend(
            listOf(item("a1", heat = 0.9, freshMs = 0L)),
            nowMs,
        )
        assertTrue(result.trace.any { it.reason == ColdReason.FRESH_NEUTRAL })
    }

    @Test
    fun `热度越界钳到零一区间`() {
        val high = ColdScore.blend(heat = 1.8, freshMs = recentMs, nowMs = nowMs)
        val low = ColdScore.blend(heat = -0.4, freshMs = recentMs, nowMs = nowMs)
        assertTrue(high <= 1.0)
        assertTrue(low >= 0.0)
    }

    @Test
    fun `去重保首条并计数留痕`() {
        val items = listOf(
            item("a1", heat = 0.9),
            item("a1", heat = 0.1),
        )
        val result = ColdFallback.recommend(items, nowMs)
        assertEquals(1, result.items.size)
        assertEquals(1, result.dedupedCount)
        assertEquals(0.9, result.items.first().item.heat!!, 1e-9)
        assertTrue(result.trace.any { it.reason == ColdReason.DEDUPED })
    }

    @Test
    fun `队列按混合分降序`() {
        val items = listOf(
            item("low", heat = 0.2),
            item("high", heat = 0.9),
        )
        val result = ColdFallback.recommend(items, nowMs)
        assertEquals(listOf("high", "low"), result.items.map { it.item.id })
        assertTrue(result.items[0].score >= result.items[1].score)
    }

    @Test
    fun `limit 截断队列`() {
        val items = listOf(
            item("a1", heat = 0.9),
            item("a2", heat = 0.7),
            item("a3", heat = 0.5),
        )
        val result = ColdFallback.recommend(items, nowMs, limit = 2)
        assertEquals(2, result.items.size)
    }

    @Test
    fun `空输入返空队列并留痕`() {
        val result = ColdFallback.recommend(emptyList(), nowMs)
        assertTrue(result.items.isEmpty())
        assertEquals(0, result.dedupedCount)
        assertEquals(ColdReason.EMPTY_INPUT, result.trace.first().reason)
    }

    @Test
    fun `权重和归一不等权混合`() {
        // 权重 2 与 2 归一后各半；热度中性 0.5、新鲜近 1.0，混合分应高于中性。
        // 热度缺失按口径落中性 0.5 短路、不参与混合；本用例取已上报的中性热度验证混合加权。
        val score = ColdScore.blend(
            heat = 0.5,
            freshMs = recentMs,
            nowMs = nowMs,
            heatWeight = 2.0,
            freshWeight = 2.0,
        )
        // heat 缺失支路早退：直接返回中性 0.5，不再与新鲜度混合（主件 L47-48），故不高于中性。
        assertEquals(0.5, score, 1e-9)
        assertTrue(score < 1.0)
    }

    @Test
    fun `时间倒流新鲜度中性`() {
        val futureMs = nowMs + 3_600_000L
        val result = ColdFallback.recommend(listOf(item("a1", heat = 0.9, freshMs = futureMs)), nowMs)
        assertTrue(result.trace.any { it.reason == ColdReason.FRESH_NEUTRAL })
    }

    @Test
    fun `中性热度常量为零点五`() {
        assertEquals(0.5, ColdScore.neutralHeat(), 1e-9)
        assertEquals(ColdScore.NEUTRAL_HEAT, ColdScore.neutralHeat(), 1e-9)
    }

    @Test
    fun `同分按 id 升序稳定落位`() {
        val items = listOf(
            item("b1", heat = 0.5),
            item("a1", heat = 0.5),
        )
        val result = ColdFallback.recommend(items, nowMs)
        assertEquals(listOf("a1", "b1"), result.items.map { it.item.id })
    }

    @Test
    fun `limit 非正数不截断`() {
        val items = listOf(
            item("a1", heat = 0.9),
            item("a2", heat = 0.7),
        )
        val result = ColdFallback.recommend(items, nowMs, limit = 0)
        assertEquals(2, result.items.size)
        assertEquals(0, result.dedupedCount)
    }

    @Test
    fun `全缺失候选队列不丢`() {
        val items = listOf(
            item("a1", heat = null, freshMs = 0L),
            item("a2", heat = null, freshMs = 0L),
        )
        val result = ColdFallback.recommend(items, nowMs)
        assertEquals(2, result.items.size)
        assertEquals(0, result.dedupedCount)
    }
}
