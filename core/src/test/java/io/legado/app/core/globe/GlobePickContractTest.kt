package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拾取契约单测：最近邻命中、重叠取上层、同名消歧、半径外降级兜底（不返回 null 了事）、空候选哨兵。
 */
class GlobePickContractTest {

    private fun candidate(id: Long, label: String, x: Float, y: Float, rank: Int) =
        GlobePickCandidate(id = id, label = label, x = x, y = y, rank = rank)

    @Test
    fun `nearest candidate within radius wins`() {
        val candidates = listOf(
            candidate(1, "长安", 100f, 100f, 1),
            candidate(2, "洛阳", 105f, 100f, 1),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f)
        assertTrue(result.hit)
        assertNotNull(result.chosen)
        assertEquals(1L, result.chosen!!.id)
        assertFalse(result.degraded)
    }

    @Test
    fun `overlapping topmost candidate wins by rank`() {
        val candidates = listOf(
            candidate(1, "长安", 100f, 100f, 1),
            candidate(3, "洛阳", 102f, 100f, 2),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f, GlobePickMode.TOPMOST)
        assertTrue(result.hit)
        assertEquals(3L, result.chosen!!.id)
        // 落选的同半径候选进 alternatives，供上层展开重叠清单。
        assertEquals(1, result.alternatives.size)
        assertEquals(1L, result.alternatives.first().id)
    }

    @Test
    fun `duplicate name resolves to nearest of same label`() {
        val candidates = listOf(
            candidate(2, "洛阳", 105f, 100f, 1),
            candidate(3, "洛阳", 104f, 100f, 1),
        )
        val result = GlobePickContract.pickByName(100f, 100f, candidates, "洛阳", 20f)
        assertTrue(result.hit)
        assertEquals(3L, result.chosen!!.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(2L, result.alternatives.first().id)
    }

    @Test
    fun `miss degrades to nearest fallback instead of null result`() {
        val candidates = listOf(
            candidate(9, "远方", 300f, 300f, 1),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f)
        assertFalse(result.hit)
        assertNull(result.chosen)
        assertNotNull(result.fallback)
        assertEquals(9L, result.fallback!!.id)
        assertTrue(result.degraded)
    }

    @Test
    fun `empty candidates returns empty sentinel without null`() {
        val result = GlobePickContract.pick(100f, 100f, emptyList(), 20f)
        assertFalse(result.hit)
        assertNull(result.chosen)
        assertNull(result.fallback)
        assertEquals(GlobePickResult.EMPTY, result)
    }

    @Test
    fun `nearest tie of equal distance picks earlier index`() {
        // 两候选到触点 (100f,100f) 距离平方严格相等：A(100f,90f)=100，B(110f,100f)=100；
        // NEAREST 主键相等时第二键索引升序，索引 0（前列）者胜出。
        val candidates = listOf(
            candidate(11, "洛邑", 100f, 90f, 1),
            candidate(12, "邯郸", 110f, 100f, 1),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f)
        assertTrue(result.hit)
        assertEquals(11L, result.chosen!!.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(12L, result.alternatives.first().id)
    }

    @Test
    fun `topmost tie of equal rank picks later index`() {
        // 两候选 rank 同为 Int 2，坐标均在半径内；TOPMOST 主键相等时第二键索引升序，
        // maxWith 下索引 1（后列）者胜出。
        val candidates = listOf(
            candidate(21, "邺城", 100f, 100f, 2),
            candidate(22, "许昌", 102f, 100f, 2),
        )
        val result = GlobePickContract.pick(100f, 100f, candidates, 20f, GlobePickMode.TOPMOST)
        assertTrue(result.hit)
        assertEquals(22L, result.chosen!!.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(21L, result.alternatives.first().id)
    }
}
