package io.legado.app.core.host.reliefdepthweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序包测试：正常排序、TopK 截断、两方案切换、贡献分解、
 * 全相同除零兜底、非法入参、幂等、空态齐套。
 */
class ReliefdepthWeightHostTest {

    private fun piece(id: String, volume: Double, hours: Double) =
        ReliefdepthWeightPiece(id, volume, hours)

    private fun balancedRanked(
        host: ReliefdepthWeightHost,
        pieces: List<ReliefdepthWeightPiece>,
        topK: Int = WEIGHT_DEFAULT_TOP_K
    ) = host.rank(pieces, ReliefdepthWeightScheme.BALANCED, topK)
        as ReliefdepthWeightState.Ranked

    @Test
    fun `均衡方案下按总分降序排列`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("A", 100.0, 10.0),
            piece("B", 200.0, 20.0),
            piece("C", 150.0, 5.0)
        )
        val ranked = balancedRanked(host, pieces)
        assertEquals(listOf("B", "C", "A"), ranked.scores.map { it.pieceId })
    }

    @Test
    fun `TopK 为一只取首位`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("A", 100.0, 10.0),
            piece("B", 200.0, 20.0),
            piece("C", 150.0, 5.0)
        )
        val ranked = balancedRanked(host, pieces, 1)
        assertEquals(1, ranked.topK.size)
        assertEquals("B", ranked.topK.first().pieceId)
    }

    @Test
    fun `TopK 为零前列为空`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(piece("A", 100.0, 10.0), piece("B", 200.0, 20.0))
        val ranked = balancedRanked(host, pieces, 0)
        assertTrue(ranked.topK.isEmpty())
        assertEquals(2, ranked.scores.size)
    }

    @Test
    fun `TopK 超过总数取全量`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(piece("A", 100.0, 10.0), piece("B", 200.0, 20.0))
        val ranked = balancedRanked(host, pieces, 99)
        assertEquals(2, ranked.topK.size)
    }

    @Test
    fun `剔料优先方案抬高高剔料件名次`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("X", 100.0, 20.0),
            piece("Y", 200.0, 10.0)
        )
        val ranked = host.rank(pieces, ReliefdepthWeightScheme.VOLUME_FIRST, 99)
            as ReliefdepthWeightState.Ranked
        assertEquals("Y", ranked.scores.first().pieceId)
    }

    @Test
    fun `均衡方案同分按编号升序兜底`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("Y", 200.0, 10.0),
            piece("X", 100.0, 20.0)
        )
        val ranked = balancedRanked(host, pieces)
        assertEquals("X", ranked.scores.first().pieceId)
    }

    @Test
    fun `逐条贡献分解两段得分与占比正确`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("A", 100.0, 10.0),
            piece("B", 200.0, 20.0)
        )
        val ranked = balancedRanked(host, pieces)
        val b = ranked.scores.first { it.pieceId == "B" }
        assertEquals(0.5, b.volumePart, 1e-6)
        assertEquals(0.5, b.laborPart, 1e-6)
        assertEquals(0.5, b.volumeShare, 1e-6)
        assertEquals(0.5, b.laborShare, 1e-6)
    }

    @Test
    fun `每件两段占比之和为一`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("A", 100.0, 10.0),
            piece("B", 200.0, 20.0),
            piece("C", 150.0, 5.0)
        )
        val ranked = balancedRanked(host, pieces)
        for (score in ranked.scores) {
            assertEquals(1.0, score.volumeShare + score.laborShare, 1e-6)
        }
    }

    @Test
    fun `空列表返回空排序结果不抛异常`() {
        val host = ReliefdepthWeightHost()
        val ranked = balancedRanked(host, emptyList())
        assertTrue(ranked.scores.isEmpty())
        assertTrue(ranked.topK.isEmpty())
    }

    @Test
    fun `负剔料量返回非法`() {
        val host = ReliefdepthWeightHost()
        val state = host.rank(listOf(piece("A", -1.0, 10.0)), ReliefdepthWeightScheme.BALANCED, 5)
        assertTrue(state is ReliefdepthWeightState.Invalid)
        assertEquals(
            RELIEFDEPTH_WEIGHT_ERR_NEGATIVE,
            (state as ReliefdepthWeightState.Invalid).errorCode
        )
    }

    @Test
    fun `负工时返回非法`() {
        val host = ReliefdepthWeightHost()
        val state = host.rank(listOf(piece("A", 10.0, -2.0)), ReliefdepthWeightScheme.BALANCED, 5)
        assertEquals(
            RELIEFDEPTH_WEIGHT_ERR_NEGATIVE,
            (state as ReliefdepthWeightState.Invalid).errorCode
        )
    }

    @Test
    fun `NaN 入参返回非数值错误`() {
        val host = ReliefdepthWeightHost()
        val state = host.rank(
            listOf(piece("A", Double.NaN, 10.0)),
            ReliefdepthWeightScheme.BALANCED,
            5
        )
        assertEquals(
            RELIEFDEPTH_WEIGHT_ERR_NAN,
            (state as ReliefdepthWeightState.Invalid).errorCode
        )
    }

    @Test
    fun `空编号返回编号非法`() {
        val host = ReliefdepthWeightHost()
        val state = host.rank(listOf(piece("  ", 10.0, 10.0)), ReliefdepthWeightScheme.BALANCED, 5)
        assertEquals(
            RELIEFDEPTH_WEIGHT_ERR_BLANK_ID,
            (state as ReliefdepthWeightState.Invalid).errorCode
        )
    }

    @Test
    fun `无穷入参返回无穷错误`() {
        val host = ReliefdepthWeightHost()
        val state = host.rank(
            listOf(piece("A", Double.POSITIVE_INFINITY, 10.0)),
            ReliefdepthWeightScheme.BALANCED,
            5
        )
        assertEquals(
            RELIEFDEPTH_WEIGHT_ERR_INFINITE,
            (state as ReliefdepthWeightState.Invalid).errorCode
        )
    }

    @Test
    fun `全相同入参归一化取中性值 不除零`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(piece("A", 100.0, 10.0), piece("B", 100.0, 10.0))
        val ranked = balancedRanked(host, pieces)
        assertEquals(2, ranked.scores.size)
        for (score in ranked.scores) {
            assertTrue(score.totalScore in 0.0..1.0)
        }
    }

    @Test
    fun `同输入两次排序顺序一致 幂等`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(
            piece("A", 100.0, 10.0),
            piece("B", 200.0, 20.0),
            piece("C", 150.0, 5.0)
        )
        val first = balancedRanked(host, pieces).scores.map { it.pieceId }
        val second = balancedRanked(host, pieces).scores.map { it.pieceId }
        assertEquals(first, second)
    }

    @Test
    fun `新建宿主初始为非法空态`() {
        val host = ReliefdepthWeightHost()
        assertTrue(host.state() is ReliefdepthWeightState.Invalid)
        assertEquals(0, host.currentPieceCount())
    }

    @Test
    fun `复位后回到非法空态`() {
        val host = ReliefdepthWeightHost()
        host.rank(listOf(piece("A", 100.0, 10.0)), ReliefdepthWeightScheme.BALANCED, 5)
        host.reset()
        assertTrue(host.state() is ReliefdepthWeightState.Invalid)
        assertEquals(0, host.rankCallCount())
        assertEquals(0, host.invalidCallCount())
    }

    @Test
    fun `zero volume and hours stay valid at lower bound`() {
        val host = ReliefdepthWeightHost()
        val ranked = balancedRanked(host, listOf(piece("A", 0.0, 0.0)))
        assertEquals(1, ranked.scores.size)
        val a = ranked.scores.first { it.pieceId == "A" }
        assertEquals(0.25, a.volumePart, 1e-6)
        assertEquals(0.25, a.laborPart, 1e-6)
        assertEquals(0.5, a.totalScore, 1e-6)
    }

    @Test
    fun `topK equal to total size keeps all entries`() {
        val host = ReliefdepthWeightHost()
        val pieces = listOf(piece("A", 100.0, 10.0), piece("B", 200.0, 20.0))
        val ranked = balancedRanked(host, pieces, 2)
        assertEquals(2, ranked.topK.size)
    }
}
