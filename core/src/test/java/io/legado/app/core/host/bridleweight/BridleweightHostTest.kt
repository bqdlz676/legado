package io.legado.app.core.host.bridleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试（JUnit4）。
 * 覆盖：两套方案排序方向、TopK 截取、贡献分解、空名册、非法里程/周转/编号/TopK、
 * 除零保护、同分次序、幂等、空态与统计汇总。断言落到名次、占比与错误码。
 */
class BridleweightHostTest {

    private val host = BridleweightHost()

    private fun horse(id: String, range: Double, relay: Int) =
        WeightHorse(id = id, rangeKm = range, relayCount = relay)

    @Test
    fun `均衡方案周转占优的马匹排前`() {
        val roster = listOf(horse("A", 100.0, 2), horse("B", 60.0, 10))
        val state = host.rank(roster, WeightScheme.BALANCED, 2, 0L)
        assertEquals(WeightCode.OK, state.code)
        assertEquals("B", state.scores.first().horseId)
        assertEquals(1, state.scores.first().rank)
    }

    @Test
    fun `里程优先方案里程占优的马匹排前`() {
        val roster = listOf(horse("A", 100.0, 2), horse("B", 60.0, 10))
        val state = host.rank(roster, WeightScheme.RANGE_FIRST, 2, 0L)
        assertEquals(WeightCode.OK, state.code)
        assertEquals("A", state.scores.first().horseId)
    }

    @Test
    fun `均衡方案权重记为各半`() {
        val roster = listOf(horse("A", 100.0, 2))
        val state = host.rank(roster, WeightScheme.BALANCED, 1, 0L)
        val score = state.scores.first()
        assertEquals(0.5, score.rangeWeight, 1e-9)
        assertEquals(0.5, score.relayWeight, 1e-9)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val roster = listOf(horse("A", 100.0, 2), horse("B", 60.0, 10), horse("C", 80.0, 6))
        val state = host.rank(roster, WeightScheme.BALANCED, 2, 0L)
        assertEquals(2, state.scores.size)
    }

    @Test
    fun `里程段与周转段占比之和为一`() {
        val roster = listOf(horse("A", 100.0, 2), horse("B", 60.0, 10))
        val state = host.rank(roster, WeightScheme.BALANCED, 2, 0L)
        for (score in state.scores) {
            assertEquals(1.0, score.rangeShare + score.relayShare, 1e-9)
        }
    }

    @Test
    fun `空名册返回空名册错误码`() {
        val state = host.rank(emptyList(), WeightScheme.BALANCED, 3, 0L)
        assertEquals(WeightCode.EMPTY_ROSTER, state.code)
        assertTrue(state.scores.isEmpty())
    }

    @Test
    fun `负里程判非法`() {
        val state = host.rank(listOf(horse("A", -10.0, 2)), WeightScheme.BALANCED, 1, 0L)
        assertEquals(WeightCode.INVALID_RANGE, state.code)
    }

    @Test
    fun `负周转判非法`() {
        val state = host.rank(listOf(horse("A", 100.0, -1)), WeightScheme.BALANCED, 1, 0L)
        assertEquals(WeightCode.INVALID_RELAY, state.code)
    }

    @Test
    fun `NaN 里程判非法`() {
        val state = host.rank(listOf(horse("A", Double.NaN, 2)), WeightScheme.BALANCED, 1, 0L)
        assertEquals(WeightCode.INVALID_RANGE, state.code)
    }

    @Test
    fun `TopK 小于一判非法`() {
        val roster = listOf(horse("A", 100.0, 2))
        val state = host.rank(roster, WeightScheme.BALANCED, 0, 0L)
        assertEquals(WeightCode.INVALID_TOPK, state.code)
    }

    @Test
    fun `空编号判非法`() {
        val state = host.rank(listOf(horse(" ", 100.0, 2)), WeightScheme.BALANCED, 1, 0L)
        assertEquals(WeightCode.INVALID_ID, state.code)
    }

    @Test
    fun `同一名册两次排序名次一致幂等`() {
        val roster = listOf(horse("A", 100.0, 2), horse("B", 60.0, 10))
        val first = host.rank(roster, WeightScheme.BALANCED, 2, 1L)
        val second = host.rank(roster, WeightScheme.BALANCED, 2, 9L)
        assertEquals(first.scores.map { it.horseId }, second.scores.map { it.horseId })
    }

    @Test
    fun `全零里程名册除零保护不崩溃`() {
        val roster = listOf(horse("A", 0.0, 0), horse("B", 0.0, 0))
        val state = host.rank(roster, WeightScheme.BALANCED, 2, 0L)
        assertEquals(WeightCode.OK, state.code)
        assertEquals(0.0, state.scores.first().score, 1e-9)
    }

    @Test
    fun `周转为零时贡献全部归入里程段`() {
        val roster = listOf(horse("A", 100.0, 0))
        val state = host.rank(roster, WeightScheme.BALANCED, 1, 0L)
        val score = state.scores.first()
        assertEquals(1.0, score.rangeShare, 1e-9)
        assertEquals(0.0, score.relayShare, 1e-9)
    }

    @Test
    fun `同分按编号升序兜底`() {
        val roster = listOf(horse("B", 50.0, 5), horse("A", 50.0, 5))
        val state = host.rank(roster, WeightScheme.BALANCED, 2, 0L)
        assertEquals("A", state.scores.first().horseId)
        assertEquals("B", state.scores.last().horseId)
    }

    @Test
    fun `TopK 超出名册大小取全表`() {
        val roster = listOf(horse("A", 100.0, 2))
        val state = host.rank(roster, WeightScheme.BALANCED, 99, 0L)
        assertEquals(1, state.scores.size)
    }

    @Test
    fun `空状态得分列表为空`() {
        val empty = host.emptyState()
        assertTrue(empty.scores.isEmpty())
    }

    @Test
    fun `空统计件条数为零`() {
        assertEquals(0, WeightStats.Empty.scoredCount)
        assertEquals(0.0, WeightStats.Empty.avgTopScore, 1e-9)
    }
}
