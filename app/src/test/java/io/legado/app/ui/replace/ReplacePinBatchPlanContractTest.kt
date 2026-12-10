package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批量规划决策表回归 pin（ReplacePin 前缀，WB235 专属）。
 *
 * 只钉既有行为，不引入新语义（W22）；既有 [ReplaceBatchPlannerTest] 为功能单测，本件按决策表
 * 角补行锚回归：每条断言注释注明被 pin 的源码行号；常量沿用既有实现，不新增口径。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/replace/ReplaceBatchPlanner.kt
 *  - app/src/main/java/io/legado/app/ui/replace/ReplaceBatchState.kt
 *
 * 纯 JVM，不引平台 / 视图类型；只用既有公开签名，不反射私有成员；本件不跑编译，红绿只认云端 CI。
 */
class ReplacePinBatchPlanContractTest {

    private fun entry(chapterIndex: Int, ordinal: Int = 0, replacements: Int) =
        BatchEntry(chapterIndex = chapterIndex, ordinal = ordinal, replacements = replacements)

    private fun plan(vararg entries: BatchEntry): ReplaceBatchState =
        ReplaceBatchPlanner.plan(entries.toList())

    @Test
    fun `单条目规划落已规划态块数与总处数回挂`() {
        // Planner.kt L30 plan 入口；L59 total = entries.sumOf；L60 落 Planned。
        // BatchState.kt L113 Planned；L118 chunkCount；L37 ReplaceChunk(chapterIndex, ordinal, replacements)。
        val state = plan(entry(0, replacements = 10))

        val planned = state as ReplaceBatchState.Planned
        assertEquals(1, planned.chunkCount)
        assertEquals(10, planned.totalReplacements)
        assertEquals(0, planned.chunks.first().chapterIndex)
        assertEquals(0, planned.chunks.first().ordinal)
        assertEquals(10, planned.chunks.first().replacements)
    }

    @Test
    fun `条目按章下标同章序号确定序排列`() {
        // Planner.kt L50 sortedWith(compareBy(chapterIndex, ordinal))：不依赖 hash 序或输入偶然次序。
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
    fun `空条目集拒绝原因空块集`() {
        // Planner.kt L31 rejectIfEmpty；L156 entries.isEmpty()；L157-160 落 Rejected(EMPTY_BLOCK_SET)。
        // BatchState.kt L60 EMPTY_BLOCK_SET。
        val state = plan()

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.EMPTY_BLOCK_SET, rejected.reason)
    }

    @Test
    fun `负处数拒绝不按零兜底`() {
        // Planner.kt L34 firstOrNull { replacements < 0 }；L36-39 落 Rejected(NEGATIVE_REPLACEMENT_COUNT)。
        // BatchState.kt L63 NEGATIVE_REPLACEMENT_COUNT；detail 带回非法章 / 序号 / 处数。
        val state = plan(entry(0, replacements = -1))

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.NEGATIVE_REPLACEMENT_COUNT, rejected.reason)
        assertTrue(rejected.detail.contains("-1"))
    }

    @Test
    fun `同章同序号重复入块拒绝不静默合并`() {
        // Planner.kt L42 findDuplicate；L168-170 seen 集合首遇重复即返；L44-47 落 Rejected(DUPLICATE)。
        // BatchState.kt L66 DUPLICATE_CHAPTER_ORDINAL。
        val state = plan(
            entry(0, ordinal = 0, replacements = 10),
            entry(0, ordinal = 0, replacements = 20),
        )

        val rejected = state as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.DUPLICATE_CHAPTER_ORDINAL, rejected.reason)
    }

    @Test
    fun `拆分后块数超上限拒绝不截断后段`() {
        // Planner.kt L52 chunks.size > MAX_CHUNK_COUNT；L53-56 落 Rejected(TOO_MANY_CHUNKS)。
        // BatchState.kt L69 TOO_MANY_CHUNKS；L94 MAX_CHUNK_COUNT=50（沿用既有实现，不新增口径）。
        val entries = (0 until ReplaceBatchLimits.MAX_CHUNK_COUNT + 1)
            .map { entry(it, replacements = 1) }

        val rejected = ReplaceBatchPlanner.plan(entries) as ReplaceBatchState.Rejected
        assertEquals(BatchRejectReason.TOO_MANY_CHUNKS, rejected.reason)
    }

    @Test
    fun `单块超处数上限拆连续序号块且处数守恒`() {
        // Planner.kt L176 splitEntry；L177 ≤ 上限原样成块；L184 take=min(上限, remaining)；L185-187 续序号。
        // BatchState.kt L84 MAX_CHUNK_REPLACEMENTS=50（沿用既有实现，不新增口径）；L59 总数守恒。
        val planned = plan(entry(0, replacements = 120)) as ReplaceBatchState.Planned

        assertEquals(listOf(50, 50, 20), planned.chunks.map { it.replacements })
        assertEquals(listOf(0, 1, 2), planned.chunks.map { it.ordinal })
        assertEquals(120, planned.totalReplacements)
        assertEquals(120, planned.chunks.sumOf { it.replacements })
    }

    @Test
    fun `块成功推进回滚点累计处数入执行中态`() {
        // Planner.kt L87 onChunkSucceeded；L95 cumulative 累计；L96 pointsUpTo 回滚点链；L105-110 落 Running。
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val running = ReplaceBatchPlanner.reduce(
            planned,
            ReplaceBatchEvent.ChunkSucceeded(chunkIndex = 0),
        ) as ReplaceBatchState.Running

        assertEquals(1, running.completedChunks)
        assertEquals(10, running.appliedCount)
        assertEquals(1, running.points.size)
        assertEquals(0, running.points.first().chunkIndex)
        assertEquals(10, running.points.first().appliedCount)
    }

    @Test
    fun `末块成功入已完成态累计对账一致`() {
        // Planner.kt L102 completed == chunks.size；L103 落 Completed(chunkCount, appliedCount)。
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
    fun `首块失败无回滚点回到起点`() {
        // Planner.kt L121 onChunkFailed；L135 priorPoint 为 null 或 <0；L136-141 落 RolledBack(-1, 0)。
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val rolledBack = ReplaceBatchPlanner.reduce(
            planned,
            ReplaceBatchEvent.ChunkFailed(chunkIndex = 0),
        ) as ReplaceBatchState.RolledBack

        assertEquals(-1, rolledBack.pointIndex)
        assertEquals(0, rolledBack.restoredCount)
        assertEquals(0, rolledBack.failedChunkIndex)
    }

    @Test
    fun `有回滚点失败回退上一点并恢复处数`() {
        // Planner.kt L128-129 Running 取尾回滚点；L143-148 落 RolledBack(priorPoint)。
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
    fun `非可执行态收到推进或失败事件原样保留`() {
        // Planner.kt L91-92 / L125-126 chunksOf 为 null（空闲 / 拒绝 / 已完成）时原样返回当前态。
        val rejected = plan()
        val idleKept = ReplaceBatchPlanner.reduce(ReplaceBatchState.Idle, ReplaceBatchEvent.ChunkSucceeded(0))
        val rejectedKept = ReplaceBatchPlanner.reduce(rejected, ReplaceBatchEvent.ChunkFailed(0))

        assertEquals(ReplaceBatchState.Idle, idleKept)
        assertEquals(rejected, rejectedKept)
    }

    @Test
    fun `越界块下标事件原样保留当前计划态`() {
        // Planner.kt L92 / L126 chunkIndex !in chunks.indices 时原样返回，不越界取块。
        val planned = plan(entry(0, replacements = 10), entry(1, replacements = 20))
        val kept = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.ChunkSucceeded(chunkIndex = 99))

        assertEquals(planned, kept)
    }

    @Test
    fun `规划请求事件经迁移入口分派到规划`() {
        // Planner.kt L70 reduce；L74 PlanRequested 分派 plan(event.entries)。
        val state = ReplaceBatchPlanner.reduce(
            ReplaceBatchState.Idle,
            ReplaceBatchEvent.PlanRequested(listOf(entry(0, replacements = 10))),
        )

        assertTrue(state is ReplaceBatchState.Planned)
        assertEquals(10, (state as ReplaceBatchState.Planned).totalReplacements)
    }

    @Test
    fun `重置事件回到空闲态`() {
        // Planner.kt L77 Reset → ReplaceBatchState.Idle；BatchState.kt L105 Idle 初始态。
        val planned = plan(entry(0, replacements = 10))
        val afterReset = ReplaceBatchPlanner.reduce(planned, ReplaceBatchEvent.Reset)

        assertEquals(ReplaceBatchState.Idle, afterReset)
    }

    @Test
    fun `同输入两次规划逐字段一致幂等`() {
        // Planner.kt L30 纯函数出口：不读时钟、不持可变状态，同一输入两次规划结论逐字段一致。
        val entries = listOf(entry(1, replacements = 20), entry(0, replacements = 10))

        val first = ReplaceBatchPlanner.plan(entries)
        val second = ReplaceBatchPlanner.plan(entries)

        assertEquals(first, second)
    }
}
