package io.legado.app.core.text.layout.batch

/**
 * 一轮批跑的结果快照：断点游标、盘点表、逐批结果与跳过清单。
 *
 * @property cursor 跑完后的游标，可序列化存盘供下次续排。
 * @property stats 本轮盘点。
 * @property results 逐批结果，按批序排列。
 * @property skipped 失败批结果清单；章级定位与原因回源用。
 * @property halted 是否连续失败达阈值主动停住；false 表示排完（含空书）或中途由游标结束。
 */
data class BatchRunOutcome(
    val cursor: BatchCursor,
    val stats: BatchStats,
    val results: List<BatchResult>,
    val skipped: List<BatchResult>,
    val halted: Boolean,
)

/**
 * 纯状态机批跑器：注入「排一批」函数与连续失败阈值，从游标处逐批推进。
 *
 * 〔驱动口径〕失败批记入 [BatchRunOutcome.skipped] 后继续下一批；连续失败批数达到阈值
 * 即停并标 [BatchRunOutcome.halted]，不再往后排。成功一批把连续失败计数清零。
 *
 * 〔边界〕本件不 sleep、不做 IO、不读平台状态；落盘、重试、超时挂钟归上层接线。
 * 阈值非正收口为 1：至少允许一次失败，再连续失败一次即停。
 *
 * @param processBatch 排一批的注入函数：入参批次，出参单批结果；纯函数最宜，副作用归上层。
 * @param maxConsecutiveFailures 连续失败批数阈值，达到即停。
 */
class BatchRunner(
    private val processBatch: (Batch) -> BatchResult,
    maxConsecutiveFailures: Int,
) {
    private val maxConsecutiveFailures = maxConsecutiveFailures.coerceAtLeast(1)

    /**
     * 从 [cursor] 处跑完一轮；不传游标则新开一轮。返回跑完后的快照，不抛业务异常——
     * 注入函数自身抛出的异常原样上抛，由上层决定跳过整书还是挂起重试。
     */
    fun run(plan: BatchPlan, cursor: BatchCursor = BatchCursor(plan)): BatchRunOutcome {
        val results = mutableListOf<BatchResult>()
        val skipped = mutableListOf<BatchResult>()
        var consecutiveFailures = 0
        var longestConsecutive = 0
        var skippedChapters = 0
        var halted = false

        while (!cursor.isDone()) {
            val batch = plan.batches[cursor.nextBatchIndex]
            val result = processBatch(batch)
            cursor.advance(batch, result)
            results += result

            if (result.ok) {
                consecutiveFailures = 0
            } else {
                consecutiveFailures++
                longestConsecutive = maxOf(longestConsecutive, consecutiveFailures)
                skipped += result
                skippedChapters += batch.chapterCount
                if (consecutiveFailures >= maxConsecutiveFailures) {
                    halted = true
                    break
                }
            }
        }

        val stats = BatchStats(
            totalBatches = plan.batches.size,
            doneChapters = cursor.doneChapters,
            skippedChapters = skippedChapters,
            halted = halted,
            longestConsecutiveFailures = longestConsecutive,
        )
        return BatchRunOutcome(
            cursor = cursor,
            stats = stats,
            results = results,
            skipped = skipped,
            halted = halted,
        )
    }
}
