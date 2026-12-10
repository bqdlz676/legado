package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceBatchPlanner] 与 [ReplaceBatchState] 批量执行计划 / 回滚点状态机单测。
 *
 * 覆盖：单章单块 / 多章多块 / 超上限拆分序号 / 成功推进回滚点 / 失败回退上一回滚点 / 首块失败回到
 * 起点 / 全部成功 / 空块集拒绝 / 负处数拒绝 / 重复入块拒绝 / 幂等 / 总计数守恒 / 块数超限拒绝 /
 * 正好等于上限 / 回滚后再执行 / 确定序 / 超限边界拆分 / 回滚态保留计划 / 重置；每个 sealed 分支与
 * 每条拒绝原因码至少一条断言。本件不跑编译，红绿只认云端 CI；断言均为可失败断言，禁空转断言。
 */
class ReplaceBatchPlannerTest {

    private fun entry(
        chapterIndex: Int,
        ordinal: Int = 0,
        replacements: Int,
    ) = BatchEntry(chapterIndex = chapterIndex, ordinal = ordinal, replacements = replacements)

    private fun plan(vararg entries: BatchEntry): ReplaceBatchState =
        ReplaceBatchPlanner.plan(entries.toList())

    @Test
    fun `single chapter single chunk enters planned carrying chunk count`() {
        val state = plan(entry(0, replacements = 10))

        val planned = state as ReplaceBatchState.Planned
        assertEquals(1, planned.chunkCount)
        assertEquals(10, planned.totalReplacements)
        assertEquals(0, planned.chunks[0].chapterIndex)
        assertEquals(0, planned.chunks[0].ordinal)
    }

    @Test
    fun `multiple chapters produce chunks ordered by chapter index`() {
        val state = plan(
            entry(2, replacements = 5),
            entry(0, replacements = 7),
            entry(1, replacements = 3),
        )

        val planned = state as ReplaceBatchState.Planned
        assertEquals(listOf(0, 1, 2), planned.chunks.map { it.chapterIndex })
        assertEquals(15, planned.totalReplacements)
    }

    @Test
    fun `chapter over limit splits into consecutive ordinal chunks`() {
        val state = plan(entry(0, replacements = 120))

        val planned = state as ReplaceBatchState.Planned
        assertEquals(listOf(50, 50, 20), planned.chunks.map { it.replacements })
        assertEquals(listOf(0, 1, 2), planned.chunks.map { it.ordinal })
    }

    @Test
    fun `success advances rollback point with cumulative count`() {
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val running = ReplaceBatchPlanner.reduce(
            planned,
            ReplaceBatchEvent.ChunkSucceeded(chunkIndex = 0),
        ) as ReplaceBatchState.Running

        assertEquals(1, running.completedChunks)
        assertEquals(10, running.appliedCount)
        assertEquals(1, running.points.size)
        assertEquals(0, running.points[0].chunkIndex)
        assertEquals(10, running.points[0].appliedCount)
    }

    @Test
    fun `failure rolls back to previous rollback point and restores count`() {
        val planned = plan(
            entry(0, replacements = 10),
            entry(1, replacements = 20),
            entry(2, replacements = 30),
        )
        val afterFirst = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.ChunkSucceeded(0))
        val afterSecond = ReplaceBatchPlanner.reduce(afterFirst, ReplaceBatchEvent.ChunkSucceeded(1))
        val rolledBack = ReplaceBatchPlanner.reduce(
            afterSecond,
            ReplaceBatchEvent.ChunkFailed(chunkIndex = 2),
        ) as ReplaceBatchState.RolledBack

        assertEquals(1, rolledBack.pointIndex)
        assertEquals(30, rolledBack.restoredCount)
        assertEquals(2, rolledBack.failedChunkIndex)
    }

    @Test
    fun `first chunk failure has no rollback point and returns to start`() {
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val rolledBack = ReplaceBatchPlanner.reduce(
            planned,
            ReplaceBatchEvent.ChunkFailed(chunkIndex = 0),
        ) as ReplaceBatchState.RolledBack

        assertEquals(-1, rolledBack.pointIndex)
        assertEquals(0, rolledBack.restoredCount)
    }

    @Test
    fun `all chunks succeed enters completed with total count`() {
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val afterFirst = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.ChunkSucceeded(0))
        val completed = ReplaceBatchPlanner.reduce(
            afterFirst,
            ReplaceBatchEvent.ChunkSucceeded(chunkIndex = 1),
        ) as ReplaceBatchState.Completed

        assertEquals(2, completed.chunkCount)
        assertEquals(30, completed.appliedCount)
    }

    @Test
    fun `empty entry set is rejected`() {
        val state = plan()

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.EMPTY_BLOCK_SET, rejected.reason)
    }

    @Test
    fun `negative replacement count is rejected`() {
        val state = plan(entry(0, replacements = -1))

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.NEGATIVE_REPLACEMENT_COUNT, rejected.reason)
        assertTrue(rejected.detail.contains("-1"))
    }

    @Test
    fun `duplicate chapter ordinal entry is rejected`() {
        val state = plan(
            entry(0, ordinal = 0, replacements = 10),
            entry(0, ordinal = 0, replacements = 20),
        )

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.DUPLICATE_CHAPTER_ORDINAL, rejected.reason)
    }

    @Test
    fun `planning twice yields identical plan and is idempotent`() {
        val entries = listOf(entry(1, replacements = 20), entry(0, replacements = 10))

        val first = ReplaceBatchPlanner.plan(entries)
        val second = ReplaceBatchPlanner.plan(entries)

        assertEquals(first, second)
        val firstRunning = ReplaceBatchPlanner.reduce(first, ReplaceBatchEvent.ChunkSucceeded(0))
        val secondRunning = ReplaceBatchPlanner.reduce(second, ReplaceBatchEvent.ChunkSucceeded(0))
        assertEquals(firstRunning, secondRunning)
    }

    @Test
    fun `total replacement count conserved across splitting`() {
        val planned = plan(entry(0, replacements = 120), entry(1, replacements = 80))
            as ReplaceBatchState.Planned

        assertEquals(200, planned.totalReplacements)
        assertEquals(200, planned.chunks.sumOf { it.replacements })
    }

    @Test
    fun `chunk count over limit is rejected`() {
        val entries = (0 until ReplaceBatchLimits.MAX_CHUNK_COUNT + 1)
            .map { entry(it, replacements = 1) }

        val rejected = ReplaceBatchPlanner.plan(entries) as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.TOO_MANY_CHUNKS, rejected.reason)
    }

    @Test
    fun `chunk count exactly at limit stays a single chunk`() {
        val planned = plan(
            entry(0, replacements = ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS),
        ) as ReplaceBatchState.Planned

        assertEquals(1, planned.chunks.size)
        assertEquals(ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS, planned.chunks[0].replacements)
    }

    @Test
    fun `retry after rollback resumes from restored point`() {
        val planned = plan(
            entry(0, replacements = 10),
            entry(1, replacements = 20),
            entry(2, replacements = 30),
        )
        val afterFirst = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.ChunkSucceeded(0))
        val rolledBack = ReplaceBatchPlanner.reduce(afterFirst, ReplaceBatchEvent.ChunkFailed(1))
        val running = ReplaceBatchPlanner.reduce(
            rolledBack,
            ReplaceBatchEvent.ChunkSucceeded(chunkIndex = 1),
        ) as ReplaceBatchState.Running

        assertEquals(2, running.completedChunks)
        assertEquals(30, running.appliedCount)
    }

    @Test
    fun `plan order is deterministic and independent of input order`() {
        val shuffled = listOf(
            entry(3, replacements = 4),
            entry(1, replacements = 2),
            entry(2, replacements = 3),
            entry(0, replacements = 1),
        )

        val planned = ReplaceBatchPlanner.plan(shuffled) as ReplaceBatchState.Planned

        assertEquals(listOf(0, 1, 2, 3), planned.chunks.map { it.chapterIndex })
        assertEquals(listOf(1, 2, 3, 4), planned.chunks.map { it.replacements })
    }

    @Test
    fun `one over limit beyond boundary splits into two chunks`() {
        val planned = plan(
            entry(0, replacements = ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS + 1),
        ) as ReplaceBatchState.Planned

        assertEquals(2, planned.chunks.size)
        assertEquals(ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS, planned.chunks[0].replacements)
        assertEquals(1, planned.chunks[1].replacements)
    }

    @Test
    fun `rolled back state retains chunk list for later retry`() {
        val planned = plan(
            entry(0, replacements = 10),
            entry(1, replacements = 20),
        )
        val rolledBack = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.ChunkFailed(0))
            as ReplaceBatchState.RolledBack

        assertEquals(2, rolledBack.chunks.size)
        assertFalse(rolledBack.chunks.isEmpty())
    }

    @Test
    fun `reset event returns to idle`() {
        val planned = plan(entry(0, replacements = 10))
        val afterReset = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.Reset)

        assertEquals(ReplaceBatchState.Idle, afterReset)
    }
}
