package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val chosen = requireNotNull(result.chosen) { "选中项不应为空" }
        assertEquals(1L, chosen.id)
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
        assertEquals(3L, requireNotNull(result.chosen) { "选中项不应为空" }.id)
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
        assertEquals(3L, requireNotNull(result.chosen) { "选中项不应为空" }.id)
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
        val fallback = requireNotNull(result.fallback) { "兜底项不应为空" }
        assertEquals(9L, fallback.id)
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
        assertEquals(11L, requireNotNull(result.chosen) { "选中项不应为空" }.id)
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
        assertEquals(22L, requireNotNull(result.chosen) { "选中项不应为空" }.id)
        assertEquals(1, result.alternatives.size)
        assertEquals(21L, result.alternatives.first().id)
    }

    // —— 比较器级用例：直接对内部比较器断言双向符号，与列表遍历序解耦（D-1-R1）。 ——

    @Test
    fun `nearest comparator ties on distance and breaks by index both ways`() {
        // 等距：A index 0 (100f,90f) distSq=100，B index 1 (110f,100f) distSq=100；
        // 第二键索引升序生效时 compare(A,B)<0 且 compare(B,A)>0，严格非 0。
        val cmp = GlobePickContract.nearestComparator(100f, 100f)
        val a: Pair<Int, GlobePickCandidate> = 0 to candidate(11, "洛邑", 100f, 90f, 1)
        val b: Pair<Int, GlobePickCandidate> = 1 to candidate(12, "邯郸", 110f, 100f, 1)
        assertTrue(cmp.compare(a, b) < 0)
        assertTrue(cmp.compare(b, a) > 0)
    }

    @Test
    fun `nearest comparator prefers shorter distance over index order`() {
        // 不等距：A index 0 (110f,100f) distSq=100（索引占优但距离更远），
        // B index 1 (105f,100f) distSq=25；主键距离决定胜负，与索引方向相反。
        val cmp = GlobePickContract.nearestComparator(100f, 100f)
        val a: Pair<Int, GlobePickCandidate> = 0 to candidate(12, "邯郸", 110f, 100f, 1)
        val b: Pair<Int, GlobePickCandidate> = 1 to candidate(13, "南阳", 105f, 100f, 1)
        assertTrue(cmp.compare(a, b) > 0)
        assertTrue(cmp.compare(b, a) < 0)
    }

    @Test
    fun `topmost comparator ties on rank and breaks by index both ways`() {
        // 等 rank：A index 0 rank 2，B index 1 rank 2；第二键索引升序生效时
        // compare(A,B)<0 且 compare(B,A)>0，严格非 0。
        val cmp = GlobePickContract.topmostComparator()
        val a: Pair<Int, GlobePickCandidate> = 0 to candidate(21, "邺城", 100f, 100f, 2)
        val b: Pair<Int, GlobePickCandidate> = 1 to candidate(22, "许昌", 102f, 100f, 2)
        assertTrue(cmp.compare(a, b) < 0)
        assertTrue(cmp.compare(b, a) > 0)
    }

    @Test
    fun `topmost comparator prefers higher rank over index order`() {
        // 不等 rank：A index 0 rank 1（索引占优但层级更低），B index 1 rank 2；
        // 主键 rank 决定胜负，与索引方向相反。
        val cmp = GlobePickContract.topmostComparator()
        val a: Pair<Int, GlobePickCandidate> = 0 to candidate(21, "邺城", 100f, 100f, 1)
        val b: Pair<Int, GlobePickCandidate> = 1 to candidate(22, "许昌", 102f, 100f, 2)
        assertTrue(cmp.compare(a, b) < 0)
        assertTrue(cmp.compare(b, a) > 0)
    }
}
