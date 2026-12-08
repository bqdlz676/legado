package io.legado.app.core.host.willowweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柳族双权重排序纯 JVM 单测：主路径（长度为主方案出 TopK）/ 边界（空枝表 Empty、取头数越界 Failed）/
 * 统计累加与复位三类齐，断言均为具体值。
 */
class WillowweightHostTest {

    private fun host() = WillowweightHost()

    private fun inspect(
        h: WillowweightHost,
        branches: List<WeightBranch>,
        k: Int,
        scheme: WeightScheme = WeightScheme.LENGTH_FIRST,
        nowMs: Long = 0L,
    ) {
        h.dispatch(WeightEvent.Inspect(branches = branches, k = k, scheme = scheme, nowMs = nowMs))
    }

    /** 主路径：两枝长度为主方案，长枝排第一；回读名次、枝数、取头数与总分。 */
    @Test
    fun `ready ranks longer branch first under length-first scheme`() {
        val h = host()
        inspect(
            h,
            branches = listOf(
                WeightBranch(branchId = 1, length = 100.0, diameter = 20.0),
                WeightBranch(branchId = 2, length = 50.0, diameter = 40.0),
            ),
            k = 2,
        )
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(2, h.state.branchCount)
        assertEquals(2, h.state.requestedK)
        assertEquals(1, h.state.topK[0].branchId)
        assertEquals(1, h.state.topK[0].rank)
        assertEquals(2, h.state.topK[1].branchId)
        assertEquals(2, h.state.topK[1].rank)
        assertEquals(1.5, h.state.totalScore, 1e-9)
        assertEquals(1, h.stats.readyCount)
        assertEquals(2, h.stats.rankedSeenTotal)
    }

    /** 边界：空枝表 → Empty 兜底，上榜清单为空，emptyCount +1。 */
    @Test
    fun `empty branch list falls into empty state`() {
        val h = host()
        inspect(h, branches = emptyList(), k = 1)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.EMPTY, h.lastMark)
        assertTrue(h.state.topK.isEmpty())
        assertEquals(1, h.stats.emptyCount)
    }

    /** 边界：取头数大于枝数 → Failed，错误码 2（CODE_K_INVALID），kInvalidCount +1。 */
    @Test
    fun `k above branch count fails with k invalid code`() {
        val h = host()
        inspect(
            h,
            branches = listOf(
                WeightBranch(branchId = 1, length = 100.0, diameter = 20.0),
                WeightBranch(branchId = 2, length = 50.0, diameter = 40.0),
            ),
            k = 3,
        )
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.K_INVALID, h.lastMark)
        assertEquals(WillowweightHost.CODE_K_INVALID, h.reasonCode)
        assertEquals(1, h.stats.kInvalidCount)
    }

    /** 统计累加与复位：两次事件 eventTotal=2；复位回 Empty 哨兵，累计统计不清零。 */
    @Test
    fun `reset returns to empty sentinel while stats retained`() {
        val h = host()
        inspect(
            h,
            branches = listOf(
                WeightBranch(branchId = 1, length = 100.0, diameter = 20.0),
                WeightBranch(branchId = 2, length = 50.0, diameter = 40.0),
            ),
            k = 2,
        )
        h.dispatch(WeightEvent.Reset)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
        assertTrue(h.state.topK.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }
}
