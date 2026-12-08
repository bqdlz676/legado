package io.legado.app.core.host.chrysanthblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 菊族空态兜底纯 JVM 单测：主路径（骨架齐备 Ready）/ 边界（空骨架 Empty、非法入参 Failed）/
 * 统计累加与复位三类齐，断言均为具体值，不做空断言。
 */
class ChrysanthblankHostTest {

    private fun host() = ChrysanthblankHost()

    private fun inspect(h: ChrysanthblankHost, nodes: List<SkeletonNode>, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(nodes = nodes, nowMs = nowMs))
    }

    /** 主路径：两枝以上、枝长为正、层级落在 2–999 之间、坐标有限 → Ready，占位回原节点数与层级。 */
    @Test
    fun `ready when skeleton is complete`() {
        val h = host()
        inspect(
            h,
            listOf(
                SkeletonNode(x = 1.0, y = 2.0, length = 5.0, depth = 5),
                SkeletonNode(x = 2.0, y = 3.0, length = 6.0, depth = 6),
            ),
        )
        assertEquals(BlankReason.READY, h.state.reason)
        assertTrue(h.state.resolved)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(2, h.state.fallbackNodeCount)
        assertEquals(6, h.state.fallbackDepth)
        assertEquals(1, h.stats.readyCount)
    }

    /** 边界：空骨架 → Empty 兜底 1 节点、层级 0，空骨架计数 +1。 */
    @Test
    fun `empty skeleton falls back to one placeholder node`() {
        val h = host()
        inspect(h, emptyList())
        assertEquals(BlankReason.EMPTY_SKELETON, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.EMPTY_SKELETON, h.lastMark)
        assertEquals(1, h.state.fallbackNodeCount)
        assertEquals(0, h.state.fallbackDepth)
        assertEquals(1, h.stats.emptyCount)
    }

    /** 边界：枝长为负先于一切退化判定落 Failed，错误码 1，非法计数 +1。 */
    @Test
    fun `negative branch length fails with invalid code`() {
        val h = host()
        inspect(h, listOf(SkeletonNode(x = 0.0, y = 0.0, length = -1.0, depth = 0)))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(ChrysanthblankHost.CODE_INVALID_INPUT, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    /** 边界：枝长 ±∞ 同样先于退化判定落 Failed，非法计数 +1。 */
    @Test
    fun `infinite branch length fails with invalid code`() {
        val h = host()
        inspect(
            h,
            listOf(
                SkeletonNode(x = 0.0, y = 0.0, length = Double.POSITIVE_INFINITY, depth = 0),
                SkeletonNode(x = 0.0, y = 0.0, length = Double.NEGATIVE_INFINITY, depth = 0),
            ),
        )
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(ChrysanthblankHost.CODE_INVALID_INPUT, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    /** 统计累加与复位：两次事件 eventTotal=2；复位回 Empty 哨兵，累计统计不清零。 */
    @Test
    fun `reset returns to empty sentinel while stats retained`() {
        val h = host()
        inspect(
            h,
            listOf(
                SkeletonNode(x = 1.0, y = 2.0, length = 5.0, depth = 5),
                SkeletonNode(x = 2.0, y = 3.0, length = 6.0, depth = 6),
            ),
        )
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(0, h.state.fallbackNodeCount)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }
}
