package io.legado.app.core.importer

import io.legado.app.core.importer.ImportChunkPlanner.ChunkUnit
import io.legado.app.core.importer.ImportChunkPlanner.ImportChunkRequest
import io.legado.app.core.importer.ImportChunkPlanner.Plan
import io.legado.app.core.importer.ImportChunkPlanner.PlanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ImportChunkPlanner] 导入分块推进与失败续跑裁决单测（纯 JVM，只用 org.junit）。
 * 断言落到块序列、块数、双口径进度、重试顺序、人工分流、续跑标记与重映射留痕。
 */
class ImportChunkPlannerTest {

    /** 夹具快捷构造：默认 100 总量、25 块大小、单批 8、并行允许、无中断记录。 */
    private fun request(
        total: Long = 100, chunkSize: Long = 25, completed: Set<Int> = emptySet(),
        failed: Map<Int, Int> = emptyMap(), batchSize: Int = 8, parallel: Boolean = true,
        anchor: Int? = null, previousChunkSize: Long? = null, unit: ChunkUnit = ChunkUnit.BYTES,
    ) = ImportChunkRequest(total, unit, chunkSize, completed, failed, batchSize, parallel, anchor, previousChunkSize)

    /** 取可执行分支的 Plan；不可执行分支（数据不足 / 不可受理）直接红，避免空断言冒充通过。 */
    private fun planOf(result: PlanResult): Plan = when (result) {
        is PlanResult.Normal -> result.plan
        is PlanResult.Completed -> result.plan
        is PlanResult.NeedsManual -> result.plan
        else -> error("未预期的封闭分支：$result")
    }

    // ---- 主路径与块序列 ----

    @Test
    fun `主路径全部未处理按索引序出调度序列`() {
        // 红点：序列缺块 / 顺序错 / 块数错，对应断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request()))
        assertEquals(4, plan.totalChunks)
        assertEquals(listOf(0, 1, 2, 3), plan.scheduled)
        assertEquals(4, plan.remainingChunks)
    }

    @Test
    fun `已完成块永不重做不进调度序列`() {
        // 红点：已完成块被重排进 scheduled，对应断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(completed = setOf(0, 1))))
        assertEquals(listOf(2, 3), plan.scheduled)
        assertEquals(setOf(0, 1), plan.completedChunks)
    }

    @Test
    fun `块总数按块大小向上取整`() {
        // 红点：取整方向错（应 100/30=4 而非 3），块数断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(total = 100, chunkSize = 30)))
        assertEquals(4, plan.totalChunks)
    }

    @Test
    fun `块大小大于总量只出一块`() {
        // 红点：块大小 > 总量时误出 0 块或多块，块数断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(total = 10, chunkSize = 100)))
        assertEquals(1, plan.totalChunks)
        assertEquals(listOf(0), plan.scheduled)
    }

    @Test
    fun `批次大小截断调度序列`() {
        // 红点：单批块数未生效（应只出 3 块而非全部），序列长度断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(request(total = 100, chunkSize = 10, batchSize = 3)),
        )
        assertEquals(10, plan.totalChunks)
        assertEquals(3, plan.scheduled.size)
    }

    // ---- 双口径进度 ----

    @Test
    fun `按块口径进度半数完成`() {
        // 红点：进度虚高 / 口径错，百分比断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(completed = setOf(0, 1))))
        assertEquals(50.0, plan.chunkPercent, 0.001)
    }

    @Test
    fun `按字节口径末块截断长度计进度`() {
        // 红点：末块按满块长度算会虚高；completedBytes 应为首块满额 30。
        val plan = planOf(
            ImportChunkPlanner.plan(request(total = 100, chunkSize = 30, completed = setOf(0))),
        )
        assertEquals(30L, plan.completedBytes)
        assertEquals(30.0, plan.bytesPercent, 0.001)
        assertEquals(25.0, plan.chunkPercent, 0.001)
    }

    @Test
    fun `失败块不计入完成进度不虚高`() {
        // 红点：失败块被当成完成抬高进度，双口径百分比断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(failed = mapOf(2 to 1))))
        assertEquals(0.0, plan.chunkPercent, 0.001)
        assertEquals(0.0, plan.bytesPercent, 0.001)
        assertTrue(2 in plan.scheduled)
    }

    // ---- 失败重试顺序 ----

    @Test
    fun `重试失败次数少的优先`() {
        // 红点：次数多的排前面，重试顺序断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(request(failed = mapOf(3 to 3, 1 to 1))),
        )
        assertEquals(listOf(1, 3), plan.retryOrder.map { it.index })
    }

    @Test
    fun `重试次数相同按索引升序`() {
        // 红点：次数相同未按索引排序，重试顺序断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(request(failed = mapOf(3 to 2, 1 to 2, 2 to 2))),
        )
        assertEquals(listOf(1, 2, 3), plan.retryOrder.map { it.index })
    }

    @Test
    fun `超上限失败块转人工介入不静默丢弃`() {
        // 红点：超上限块被静默丢弃或仍进重试，人工清单 / 结论断言会红。
        val result = ImportChunkPlanner.plan(request(failed = mapOf(2 to 4)))
        assertTrue(result is PlanResult.NeedsManual)
        val plan = (result as PlanResult.NeedsManual).plan
        assertEquals(1, plan.manualChunks.size)
        assertEquals(2, plan.manualChunks.first().index)
        assertEquals(4, plan.manualChunks.first().failureCount)
        assertEquals(ImportChunkPlanner.MAX_RETRIES, plan.manualChunks.first().retryLimit)
    }

    @Test
    fun `人工介入块不进本次调度序列`() {
        // 红点：人工块仍被排程，序列断言会红。
        // 总量 150 / 块 25 共 6 块，保证人工块 2、5 都在合法索引区间内。
        val plan = planOf(
            ImportChunkPlanner.plan(request(total = 150, failed = mapOf(2 to 4, 5 to 4))),
        )
        assertFalse(2 in plan.scheduled)
        assertFalse(5 in plan.scheduled)
    }

    // ---- 结论五态 ----

    @Test
    fun `全部完成落已完成态进度顶满`() {
        // 红点：全完成未落 Completed，或进度未到 100，结论 / 百分比断言会红。
        val result = ImportChunkPlanner.plan(request(completed = setOf(0, 1, 2, 3)))
        assertTrue(result is PlanResult.Completed)
        val plan = (result as PlanResult.Completed).plan
        assertEquals(0, plan.remainingChunks)
        assertEquals(100.0, plan.chunkPercent, 0.001)
        assertEquals(100.0, plan.bytesPercent, 0.001)
    }

    @Test
    fun `全部失败未超上限落正常态保留重试队列`() {
        // 红点：全失败被误判人工或清空重试队列，结论 / 队列断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(
                request(failed = mapOf(0 to 1, 1 to 1, 2 to 1, 3 to 1)),
            ),
        )
        assertEquals(4, plan.retryOrder.size)
        assertEquals(4, plan.remainingChunks)
    }

    @Test
    fun `总大小为零落数据不足态`() {
        // 红点：空源被误出调度序列或判不可受理，结论分支断言会红。
        val result = ImportChunkPlanner.plan(request(total = 0))
        assertTrue(result is PlanResult.InsufficientData)
        assertEquals("totalSize", (result as PlanResult.InsufficientData).missing.first())
    }

    @Test
    fun `总大小为负落不可受理态`() {
        // 红点：负总量被静默按 0 兜底，结论断言会红。
        val result = ImportChunkPlanner.plan(request(total = -5))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `块大小为零落不可受理态`() {
        // 红点：块大小 0 被当成缺省值放行，结论断言会红。
        val result = ImportChunkPlanner.plan(request(chunkSize = 0))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `单批块数为零落不可受理态`() {
        // 红点：batchSize 0 被放行出空调度，结论断言会红。
        val result = ImportChunkPlanner.plan(request(batchSize = 0))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `完成块索引越界落不可受理态并列明细`() {
        // 红点：越界完成块被静默剔除，结论 / 明细断言会红。
        val result = ImportChunkPlanner.plan(request(completed = setOf(9)))
        assertTrue(result is PlanResult.Unacceptable)
        val offending = (result as PlanResult.Unacceptable).offending
        assertTrue(offending.any { it == "completed=9" })
    }

    @Test
    fun `失败块索引越界落不可受理态`() {
        // 红点：越界失败块被静默忽略，结论断言会红。
        val result = ImportChunkPlanner.plan(request(failed = mapOf(9 to 1)))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `完成集与失败集重叠落不可受理态`() {
        // 红点：重叠状态被放行，结论断言会红。
        val result = ImportChunkPlanner.plan(request(completed = setOf(2), failed = mapOf(2 to 1)))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `失败次数为负落不可受理态`() {
        // 红点：负失败次数被按 0 兜底，结论断言会红。
        val result = ImportChunkPlanner.plan(request(failed = mapOf(3 to -1)))
        assertTrue(result is PlanResult.Unacceptable)
    }

    @Test
    fun `旧块大小非正落不可受理态`() {
        // 红点：previousChunkSize 0 被当成未变更放行，结论断言会红。
        val result = ImportChunkPlanner.plan(request(previousChunkSize = 0))
        assertTrue(result is PlanResult.Unacceptable)
    }

    // ---- 大规模与重映射 ----

    @Test
    fun `一万块规模调度截断且剩余计数正确`() {
        // 红点：万块规模下计数溢出 / 序列失控，块数 / 剩余断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(request(total = 100_000, chunkSize = 10)),
        )
        assertEquals(10_000, plan.totalChunks)
        assertEquals(8, plan.scheduled.size)
        assertEquals(10_000, plan.remainingChunks)
    }

    @Test
    fun `块大小变更旧完成块按区间重映射并留痕`() {
        // 红点：重映射把部分覆盖旧块误计完成，或未留痕；映射集 / notes 断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(
                request(
                    total = 100,
                    chunkSize = 25,
                    completed = setOf(0),
                    previousChunkSize = 50,
                ),
            ),
        )
        assertTrue(plan.layoutChanged)
        assertEquals(setOf(0, 1), plan.completedChunks)
        assertTrue(plan.notes.any { it.contains("重映射") })
    }

    // ---- 续跑裁决与降块建议 ----

    @Test
    fun `相邻大块连续失败建议下调块大小`() {
        // 红点：连续大块失败未触发降块建议，标记断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(request(failed = mapOf(0 to 2, 1 to 2))),
        )
        assertTrue(plan.recommendReduceChunkSize)
    }

    @Test
    fun `孤立单次失败不建议降块`() {
        // 红点：孤立失败被误判需要降块，标记断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(failed = mapOf(0 to 2))))
        assertFalse(plan.recommendReduceChunkSize)
    }

    @Test
    fun `中断锚点优先排程`() {
        // 红点：锚点未排在序列首位，首元素断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(anchor = 2)))
        assertEquals(2, plan.scheduled.first())
    }

    @Test
    fun `锚点落在人工块上续跑不安全`() {
        // 红点：锚点压人工块仍判安全，安全标记 / 留痕断言会红。
        val result = ImportChunkPlanner.plan(request(failed = mapOf(2 to 4), anchor = 2))
        assertTrue(result is PlanResult.NeedsManual)
        val plan = (result as PlanResult.NeedsManual).plan
        assertFalse(plan.canSafelyResume)
        assertTrue(plan.notes.any { it.contains("人工介入块") })
    }

    @Test
    fun `正常续跑安全且快照字段齐备`() {
        // 红点：快照缺字段或误判不安全，安全标记 / 快照断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(
                request(completed = setOf(0), failed = mapOf(2 to 1), anchor = 1),
            ),
        )
        assertTrue(plan.canSafelyResume)
        val snapshot = plan.resumeSnapshot
        assertEquals(100L, snapshot.totalSize)
        assertEquals(25L, snapshot.chunkSize)
        assertEquals(setOf(0), snapshot.completedChunks)
        assertEquals(mapOf(2 to 1), snapshot.failedChunks)
        assertEquals(1, snapshot.lastInterruptChunk)
    }

    @Test
    fun `并行标志回显到裁决结果`() {
        // 红点：并行标志未回显，字段断言会红。
        val plan = planOf(ImportChunkPlanner.plan(request(parallel = false)))
        assertFalse(plan.parallelAllowed)
        assertFalse(plan.layoutChanged)
    }

    @Test
    fun `按行口径切块与字节口径同规则`() {
        // 红点：行口径下块数 / 进度规则与字节口径分叉，块数断言会红。
        val plan = planOf(
            ImportChunkPlanner.plan(
                request(total = 80, chunkSize = 20, unit = ChunkUnit.LINES),
            ),
        )
        assertEquals(4, plan.totalChunks)
        assertEquals(listOf(0, 1, 2, 3), plan.scheduled)
    }

    @Test
    fun `同输入两次裁决结果逐位一致`() {
        // 红点：裁决含随机 / 全局状态导致两次结果分叉，序列 / 百分比断言会红。
        val first = planOf(ImportChunkPlanner.plan(request(failed = mapOf(1 to 2, 3 to 1))))
        val second = planOf(ImportChunkPlanner.plan(request(failed = mapOf(1 to 2, 3 to 1))))
        assertEquals(first.scheduled, second.scheduled)
        assertEquals(first.chunkPercent, second.chunkPercent, 0.001)
        assertEquals(first.bytesPercent, second.bytesPercent, 0.001)
        assertEquals(first.retryOrder, second.retryOrder)
    }
}
