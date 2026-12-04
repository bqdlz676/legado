package io.legado.app.core.text.layout.batch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 游标与批跑状态机单测：推进 / 完成、回退记账、失败跳过续跑、阈值停住、成功清零、盘点对账。
 * 纯 JVM 夹具，注入函数直接返回预制结果，不读资产、不联网、不依赖既有包。
 */
class BatchRunnerTest {

    /** ④ 游标推进与 isDone：成功批计完成章数，失败批不计；排完置完成。 */
    @Test
    fun `cursor advances and reports done`() {
        val plan = BatchPlan.of(totalChapters = 3, rawBatchSize = 1)
        val cursor = BatchCursor(plan)

        assertFalse(cursor.isDone())

        cursor.advance(plan.batches[0], BatchResult.success(0, 4, 1))
        assertEquals(1, cursor.nextBatchIndex)
        assertEquals(1, cursor.doneChapters)
        assertFalse(cursor.isDone())

        cursor.advance(plan.batches[1], BatchResult.failure(1, BatchReason.UNKNOWN))
        assertEquals(2, cursor.nextBatchIndex)
        assertEquals(1, cursor.doneChapters)

        cursor.advance(plan.batches[2], BatchResult.success(2, 5, 2))
        assertEquals(3, cursor.nextBatchIndex)
        assertEquals(2, cursor.doneChapters)
        assertTrue(cursor.isDone())
    }

    /** ⑤ 游标回退到已完成之前的批标 rewound；完成章数按回退段保守扣回。 */
    @Test
    fun `rewind before completed batches marks rewound`() {
        val plan = BatchPlan.of(totalChapters = 4, rawBatchSize = 1)
        val cursor = BatchCursor(plan)
        repeat(4) { i ->
            cursor.advance(plan.batches[i], BatchResult.success(i, 3, 1))
        }
        assertTrue(cursor.isDone())
        assertEquals(4, cursor.doneChapters)

        cursor.rewindTo(0)
        assertTrue(cursor.rewound)
        assertEquals(0, cursor.nextBatchIndex)
        assertEquals(0, cursor.doneChapters)
        assertFalse(cursor.isDone())

        // 回到中段：扣回 [2,4) 两段共 2 章，前两段 2 章保留。
        val middle = BatchCursor(plan)
        repeat(4) { i ->
            middle.advance(plan.batches[i], BatchResult.success(i, 3, 1))
        }
        middle.rewindTo(2)
        assertTrue(middle.rewound)
        assertEquals(2, middle.nextBatchIndex)
        assertEquals(2, middle.doneChapters)
    }

    /** ⑥ 单批失败记入 skipped 且继续：后续成功批照常排完，不停机。 */
    @Test
    fun `failed batch recorded in skipped and runner continues`() {
        val plan = BatchPlan.of(totalChapters = 3, rawBatchSize = 1)
        val runner = BatchRunner(
            processBatch = { batch ->
                if (batch.batchIndex == 0) {
                    BatchResult.failure(0, BatchReason.OVERFLOW)
                } else {
                    BatchResult.success(batch.startChapter, 4, 1)
                }
            },
            maxConsecutiveFailures = 3,
        )

        val outcome = runner.run(plan)

        assertFalse(outcome.halted)
        assertEquals(3, outcome.results.size)
        assertEquals(1, outcome.skipped.size)
        assertEquals(BatchReason.OVERFLOW, outcome.skipped[0].reason)
        assertEquals(2, outcome.stats.doneChapters)
        assertEquals(1, outcome.stats.skippedChapters)
    }

    /** ⑦ 连续失败达到阈值即 halted 停住：阈值 2，第三批不再被调用。 */
    @Test
    fun `consecutive failures reaching threshold halts`() {
        val plan = BatchPlan.of(totalChapters = 4, rawBatchSize = 1)
        var attempted = 0
        val runner = BatchRunner(
            processBatch = { batch ->
                attempted++
                BatchResult.failure(batch.startChapter, BatchReason.UNKNOWN)
            },
            maxConsecutiveFailures = 2,
        )

        val outcome = runner.run(plan)

        assertTrue(outcome.halted)
        assertEquals(2, attempted)
        assertEquals(2, outcome.results.size)
        assertEquals(2, outcome.skipped.size)
        assertEquals(0, outcome.stats.doneChapters)
        assertEquals(2, outcome.stats.skippedChapters)
        assertEquals(2, outcome.stats.longestConsecutiveFailures)
        assertEquals(2, outcome.cursor.nextBatchIndex)
    }

    /** ⑧ 成功一批清零连续失败计数：失败被成功隔开，最长连续失败为 1，不触发停机。 */
    @Test
    fun `successful batch resets consecutive failure counter`() {
        val plan = BatchPlan.of(totalChapters = 6, rawBatchSize = 1)
        val runner = BatchRunner(
            processBatch = { batch ->
                if (batch.batchIndex % 2 == 0) {
                    BatchResult.failure(batch.startChapter, BatchReason.UNKNOWN)
                } else {
                    BatchResult.success(batch.startChapter, 4, 1)
                }
            },
            maxConsecutiveFailures = 2,
        )

        val outcome = runner.run(plan)

        assertFalse(outcome.halted)
        assertEquals(6, outcome.results.size)
        assertEquals(3, outcome.skipped.size)
        assertEquals(1, outcome.stats.longestConsecutiveFailures)
        assertEquals(3, outcome.stats.doneChapters)
        assertEquals(3, outcome.stats.skippedChapters)
    }

    /** ⑩ 统计与输入一致：两成功一失败，章数 / 跳过 / 最长连续失败逐项对账。 */
    @Test
    fun `stats match mixed run input`() {
        val plan = BatchPlan.of(totalChapters = 6, rawBatchSize = 2)
        val runner = BatchRunner(
            processBatch = { batch ->
                when (batch.batchIndex) {
                    0 -> BatchResult.success(0, 10, 4)
                    1 -> BatchResult.failure(2, BatchReason.EMPTY_TEXT)
                    else -> BatchResult.success(4, 12, 5)
                }
            },
            maxConsecutiveFailures = 3,
        )

        val outcome = runner.run(plan)
        val stats = outcome.stats

        assertEquals(3, stats.totalBatches)
        assertEquals(4, stats.doneChapters)
        assertEquals(2, stats.skippedChapters)
        assertFalse(stats.halted)
        assertEquals(1, stats.longestConsecutiveFailures)
        assertEquals(4, outcome.cursor.doneChapters)
    }

    /** 空书跑一轮不抛：结果空、盘点全 0、不 halted。 */
    @Test
    fun `empty book runs without throwing`() {
        val plan = BatchPlan.of(totalChapters = 0, rawBatchSize = 3)
        var attempted = 0
        val runner = BatchRunner(
            processBatch = { attempted++; BatchResult.success(0, 0, 0) },
            maxConsecutiveFailures = 2,
        )

        val outcome = runner.run(plan)

        assertEquals(0, attempted)
        assertTrue(outcome.results.isEmpty())
        assertTrue(outcome.skipped.isEmpty())
        assertFalse(outcome.halted)
        assertEquals(0, outcome.stats.totalBatches)
        assertEquals(0, outcome.stats.doneChapters)
        assertEquals(0, outcome.stats.skippedChapters)
        assertEquals(0, outcome.stats.longestConsecutiveFailures)
        assertTrue(outcome.cursor.isDone())
    }

    /** 断点续跑：从已存游标处接着排，不重排游标之前的批。 */
    @Test
    fun `runner resumes from restored cursor`() {
        val plan = BatchPlan.of(totalChapters = 4, rawBatchSize = 1)
        val restored = BatchCursor(plan).apply { rewindTo(2) }
        assertEquals(2, restored.nextBatchIndex)

        var attempted = mutableListOf<Int>()
        val runner = BatchRunner(
            processBatch = { batch ->
                attempted += batch.batchIndex
                BatchResult.success(batch.startChapter, 3, 1)
            },
            maxConsecutiveFailures = 2,
        )

        val outcome = runner.run(plan, restored)

        assertEquals(listOf(2, 3), attempted)
        assertTrue(outcome.cursor.isDone())
        assertEquals(2, outcome.stats.doneChapters)
    }
}
