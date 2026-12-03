package io.legado.app.core.importer

import kotlin.math.floor

/**
 * 书籍导入「分块推进与失败续跑裁决」纯规则内核（零平台依赖）。
 *
 * 为什么归 core：切块、已完成 / 失败分流、本次调度序列、双口径进度、中断续跑核对是
 * 纯拓扑与计数裁决，不读文件 / 网络 / 时钟、不做真实解析，可纯 JVM 单测；不引平台
 * 包、不引 ui 包（纯度闸 `check-core-purity.py` 机械判红）。同输入两次结果逐位一致。
 *
 * 〔口径冻结〕块索引 0 起始连续，末块按总量截断；已完成块永不重做；失败块次数少的
 * 优先重试、次数相同按索引升序；超 [MAX_RETRIES] 不静默丢弃，转人工介入；进度只按
 * 已完成块计，不虚高；块大小变更后旧索引按字节区间重映射并留痕，快照字段见
 * [ResumeSnapshot]；残缺 / 非法输入落封闭 [PlanResult]，禁 `null`、禁抛异常、
 * 禁静默降级。
 */
object ImportChunkPlanner {

    /** 单块失败重试次数上限：达到即转人工介入；规格未给，按 3 次兜底（见报告参数表）。 */
    const val MAX_RETRIES: Int = 3

    /** 单块失败次数达到此值，计入「大块连续失败」降块候选。 */
    const val REDUCE_HEAVY_FAILS: Int = 2

    /** 相邻失败块连续达到此长度，即建议下调块大小。 */
    const val REDUCE_RUN_LENGTH: Int = 2

    /** 进度百分比保留小数位数；四舍五入半进位。 */
    private const val PERCENT_DECIMALS: Int = 2

    /** 切块口径：按字节或按行；枚举化避免接线层把字节量当行数算块数。 */
    enum class ChunkUnit {
        /** 按字节切块；totalSize 与 chunkSize 单位为字节。 */
        BYTES,

        /** 按行切块；totalSize 与 chunkSize 单位为行数。 */
        LINES,
    }

    /**
     * 人工介入块：超重试上限，自动链路不再触碰，交上层裁决。
     *
     * @param index 块索引（0 起始）；@param failureCount 实测失败次数。
     * @param retryLimit 本件重试上限（[MAX_RETRIES]），回源核对超界依据。
     */
    data class ManualChunk(
        val index: Int,
        val failureCount: Int,
        val retryLimit: Int,
    )

    /** 失败重试条目：重试顺序裁决的最小单元。 @param index 块索引；@param failureCount 失败次数。 */
    data class RetryEntry(
        val index: Int,
        val failureCount: Int,
    )

    /**
     * 中断续跑最小快照：恢复一次导入所需的全部计数与索引字段；不可变，接线层只搬运
     * 这些字段，不另造口径。
     *
     * @param totalSize 导入总量（字节或行，随 [chunkUnit]）。
     * @param chunkSize 当前块大小（与总量同单位）。
     * @param chunkUnit 切块口径，见 [ChunkUnit]。
     * @param completedChunks 已完成块索引集合（重映射后口径）。
     * @param failedChunks 失败块索引 → 失败次数。
     * @param lastInterruptChunk 上次中断块索引；无记录为 `null`。
     * @param previousChunkSize 上次中断时块大小；未变更为 `null`。
     * @param layoutChanged 是否发生块大小口径变更（触发过重映射）。
     */
    data class ResumeSnapshot(
        val totalSize: Long,
        val chunkSize: Long,
        val chunkUnit: ChunkUnit,
        val completedChunks: Set<Int>,
        val failedChunks: Map<Int, Int>,
        val lastInterruptChunk: Int?,
        val previousChunkSize: Long?,
        val layoutChanged: Boolean,
    )

    /**
     * 导入调度请求（只读入参，本件不回写集合与映射）。
     *
     * @param totalSize 文件总字节数或总行数；<0 不可受理，=0 数据不足。
     * @param chunkUnit 切块口径，见 [ChunkUnit]。
     * @param chunkSize 单块大小（与总量同单位）；≤0 不可受理。
     * @param completedChunks 已完成块索引集合；越界不可受理。
     * @param failedChunks 失败块索引 → 失败次数；次数 <0 或越界不可受理。
     * @param batchSize 单次调度可处理块数；≤0 不可受理。
     * @param parallelAllowed 是否允许并行派发；仅回执留痕，不改块序列顺序。
     * @param lastInterruptChunk 上次中断块索引；`null` 表示无记录。
     * @param previousChunkSize 上次中断时块大小；`null` 表示口径未变更。
     */
    data class ImportChunkRequest(
        val totalSize: Long,
        val chunkUnit: ChunkUnit,
        val chunkSize: Long,
        val completedChunks: Set<Int>,
        val failedChunks: Map<Int, Int>,
        val batchSize: Int,
        val parallelAllowed: Boolean,
        val lastInterruptChunk: Int?,
        val previousChunkSize: Long?,
    )

    /**
     * 调度裁决结果：本次块序列、双口径进度、剩余块数、重试顺序与续跑标记。
     *
     * @param totalChunks 全书块总数（向上取整）。
     * @param scheduled 本次调度块索引有序列表（已按批大小截断）。
     * @param completedChunks 已完成块索引（重映射后口径）。
     * @param manualChunks 超重试上限、转人工介入的块（索引升序）。
     * @param retryOrder 可重试失败块完整顺序（次数少优先，相同按索引升序）。
     * @param remainingChunks 未完成块数（含失败块与人工块）。
     * @param chunkPercent 按块口径进度 ∈ [0,100]，只计已完成块。
     * @param bytesPercent 按字节（或行）口径进度 ∈ [0,100]，只计已完成块长度。
     * @param completedBytes 已完成块累计长度（末块按截断长度计）。
     * @param recommendReduceChunkSize 是否建议下调块大小（相邻大块连续失败时 true）。
     * @param canSafelyResume 块边界与已完成集是否一致、可否安全续跑。
     * @param resumeSnapshot 续跑最小快照字段。
     * @param layoutChanged 是否发生块大小口径变更。
     * @param parallelAllowed 入参并行标志回显；false 时接线层须串行派发。
     * @param notes 重映射、边界核对等留痕条目。
     */
    data class Plan(
        val totalChunks: Int,
        val scheduled: List<Int>,
        val completedChunks: Set<Int>,
        val manualChunks: List<ManualChunk>,
        val retryOrder: List<RetryEntry>,
        val remainingChunks: Int,
        val chunkPercent: Double,
        val bytesPercent: Double,
        val completedBytes: Long,
        val recommendReduceChunkSize: Boolean,
        val canSafelyResume: Boolean,
        val resumeSnapshot: ResumeSnapshot,
        val layoutChanged: Boolean,
        val parallelAllowed: Boolean,
        val notes: List<String>,
    )

    /**
     * 裁决封闭结论：正常 / 已完成 / 需人工介入 / 数据不足 / 不可受理 五态互斥，禁 `null`。
     */
    sealed interface PlanResult {

        /** 正常推进：尚有未完成块，本次调度序列非空或排队中。 */
        data class Normal(val plan: Plan) : PlanResult

        /** 已完成：全部块计入完成，无人工介入块。 */
        data class Completed(val plan: Plan) : PlanResult

        /** 需人工介入：存在超重试上限的块；其余块仍按计划推进。 */
        data class NeedsManual(val plan: Plan) : PlanResult

        /**
         * 数据不足：源为空或缺关键字段，无法切块推进。
         *
         * @param reason 结论短句。
         * @param missing 缺失或不可用字段名列表。
         */
        data class InsufficientData(val reason: String, val missing: List<String>) : PlanResult

        /**
         * 不可受理：标量非法、索引越界或状态集重叠，拒绝出调度序列。
         *
         * @param reason 结论短句。
         * @param offending 越界 / 冲突条目明细，便于定位是哪一项输入。
         */
        data class Unacceptable(val reason: String, val offending: List<String>) : PlanResult
    }

    /** 重映射中间产物：新口径完成集 / 失败集 + 留痕条目；不对外暴露。 */
    private data class RemapOutcome(
        val completed: Set<Int>,
        val failed: Map<Int, Int>,
        val notes: List<String>,
    )

    /**
     * 调度主入口：校验 → 切块 → 完成集重映射 → 失败分流 → 排程 → 双口径进度 → 结论。
     *
     * 校验顺序即优先级：标量闸 → 中断锚点闸 → 重映射 → 索引越界闸 → 重叠闸；任一闸
     * 命中即返回对应 sealed 分支，不混报、不降级。本函数纯：不读时钟、不抛运行时
     * 异常、不就地改动入参集合；同输入两次结论一致。
     */
    fun plan(request: ImportChunkRequest): PlanResult {
        if (request.totalSize < 0)
            return PlanResult.Unacceptable(
                "总量非法：总大小为负 ${request.totalSize}，体积不能为负",
                listOf("totalSize=${request.totalSize}"),
            )
        if (request.totalSize == 0L)
            return PlanResult.InsufficientData("空源：总大小为 0，无可导入块", listOf("totalSize"))
        if (request.chunkSize <= 0)
            return PlanResult.Unacceptable(
                "块大小非法：chunkSize=${request.chunkSize}，必须为正整数",
                listOf("chunkSize=${request.chunkSize}"),
            )
        if (request.batchSize <= 0)
            return PlanResult.Unacceptable(
                "单批块数非法：batchSize=${request.batchSize}，必须为正整数",
                listOf("batchSize=${request.batchSize}"),
            )
        if (request.previousChunkSize != null && request.previousChunkSize <= 0)
            return PlanResult.Unacceptable(
                "旧块大小非法：previousChunkSize=${request.previousChunkSize}，必须为正整数",
                listOf("previousChunkSize=${request.previousChunkSize}"),
            )
        val negativeCounts = request.failedChunks.filterValues { it < 0 }
        if (negativeCounts.isNotEmpty())
            return PlanResult.Unacceptable(
                "失败次数非法：存在负失败次数，次数不能为负",
                negativeCounts.map { "块 ${it.key} 失败次数=${it.value}" }.sorted(),
            )

        val totalChunks = ceilChunkCount(request.totalSize, request.chunkSize)
        val anchor = request.lastInterruptChunk
        if (anchor != null && anchor !in 0 until totalChunks)
            return PlanResult.Unacceptable(
                "中断锚点越界：lastInterruptChunk=$anchor，合法区间 0..${totalChunks - 1}",
                listOf("lastInterruptChunk=$anchor"),
            )

        val layoutChanged = request.previousChunkSize != null &&
            request.previousChunkSize != request.chunkSize
        val remap = remapLayout(
            oldCompleted = request.completedChunks,
            oldFailed = request.failedChunks,
            oldSize = request.previousChunkSize,
            newSize = request.chunkSize,
            total = request.totalSize,
        )
        val completed = remap.completed
        val failed = remap.failed

        val outCompleted = completed.filter { it !in 0 until totalChunks }.sorted()
        if (outCompleted.isNotEmpty())
            return PlanResult.Unacceptable(
                "完成块索引越界：合法区间 0..${totalChunks - 1}",
                outCompleted.map { "completed=$it" },
            )
        val outFailed = failed.keys.filter { it !in 0 until totalChunks }.sorted()
        if (outFailed.isNotEmpty())
            return PlanResult.Unacceptable(
                "失败块索引越界：合法区间 0..${totalChunks - 1}",
                outFailed.map { "failed=$it" },
            )
        val overlap = completed.intersect(failed.keys).sorted()
        if (overlap.isNotEmpty())
            return PlanResult.Unacceptable(
                "完成集与失败集重叠：同一索引不能既完成又失败",
                overlap.map { "chunk=$it" },
            )

        return buildPlan(request, totalChunks, completed, failed, layoutChanged, remap.notes)
    }

    /** 分流失败块、拼调度序列、算双口径进度并落结论；校验闸均已通过。 */
    private fun buildPlan(
        request: ImportChunkRequest,
        totalChunks: Int,
        completed: Set<Int>,
        failed: Map<Int, Int>,
        layoutChanged: Boolean,
        remapNotes: List<String>,
    ): PlanResult {
        val manualEntries = failed
            .filterValues { it > MAX_RETRIES }
            .map { ManualChunk(it.key, it.value, MAX_RETRIES) }
            .sortedBy { it.index }
        val manualIndexes = manualEntries.map { it.index }.toSet()

        val retryOrder = failed
            .filterValues { it <= MAX_RETRIES }
            .entries
            .sortedWith(compareBy({ it.value }, { it.key }))
            .map { RetryEntry(it.key, it.value) }
        val retryIndexes = retryOrder.map { it.index }.toSet()

        val pending = (0 until totalChunks)
            .filter { it !in completed && it !in manualIndexes }
            .toSet()

        val scheduled = mutableListOf<Int>()
        val anchor = request.lastInterruptChunk
        if (anchor != null && anchor in pending) {
            scheduled += anchor
        }
        scheduled += retryOrder.map { it.index }.filter { it in pending }
        scheduled += pending.filter { it != anchor && it !in retryIndexes }
        val capped = scheduled.take(request.batchSize)

        val remaining = totalChunks - completed.size
        val completedBytes = completed.sumOf {
            chunkLength(it, request.chunkSize, request.totalSize)
        }
        val chunkPercent = roundPercent(
            completed.size.toDouble() / totalChunks,
            completed.size == totalChunks,
        )
        val bytesPercent = roundPercent(
            completedBytes.toDouble() / request.totalSize,
            completedBytes == request.totalSize,
        )

        val notes = mutableListOf<String>()
        notes += remapNotes
        val canSafelyResume = assessResume(anchor, manualIndexes, notes)

        val snapshot = ResumeSnapshot(
            totalSize = request.totalSize,
            chunkSize = request.chunkSize,
            chunkUnit = request.chunkUnit,
            completedChunks = completed,
            failedChunks = failed,
            lastInterruptChunk = anchor,
            previousChunkSize = request.previousChunkSize,
            layoutChanged = layoutChanged,
        )

        val plan = Plan(
            totalChunks = totalChunks,
            scheduled = capped,
            completedChunks = completed,
            manualChunks = manualEntries,
            retryOrder = retryOrder,
            remainingChunks = remaining,
            chunkPercent = chunkPercent,
            bytesPercent = bytesPercent,
            completedBytes = completedBytes,
            recommendReduceChunkSize = shouldReduceChunkSize(failed),
            canSafelyResume = canSafelyResume,
            resumeSnapshot = snapshot,
            layoutChanged = layoutChanged,
            parallelAllowed = request.parallelAllowed,
            notes = notes.toList(),
        )

        return when {
            manualEntries.isNotEmpty() -> PlanResult.NeedsManual(plan)
            remaining == 0 -> PlanResult.Completed(plan)
            else -> PlanResult.Normal(plan)
        }
    }

    /** 续跑安全性核对：锚点未落人工块即安全；落在人工块上记留痕判不安全。 */
    private fun assessResume(
        anchor: Int?,
        manualIndexes: Set<Int>,
        notes: MutableList<String>,
    ): Boolean {
        if (anchor != null && anchor in manualIndexes) {
            notes += "中断锚点 $anchor 落在人工介入块上，续跑前需先裁决该块"
            return false
        }
        return true
    }

    /**
     * 块大小变更重映射：新块区间被已完成旧块全覆盖才计入新完成集（部分覆盖不计，防
     * 进度虚高）；失败块继承重叠旧块的最高失败次数，不丢持续失败信号。
     */
    private fun remapLayout(
        oldCompleted: Set<Int>,
        oldFailed: Map<Int, Int>,
        oldSize: Long?,
        newSize: Long,
        total: Long,
    ): RemapOutcome {
        if (oldSize == null || oldSize == newSize) {
            return RemapOutcome(oldCompleted, oldFailed, emptyList())
        }
        val newTotal = ceilChunkCount(total, newSize)
        val mappedCompleted = mutableSetOf<Int>()
        val mappedFailed = mutableMapOf<Int, Int>()
        for (index in 0 until newTotal) {
            val start = index * newSize
            val end = minOf(start + newSize, total)
            val firstOld = Math.floorDiv(start, oldSize).toInt()
            val lastOld = Math.floorDiv(end - 1, oldSize).toInt()
            if ((firstOld..lastOld).all { oldCompleted.contains(it) }) {
                mappedCompleted += index
            }
            val inherited = (firstOld..lastOld).mapNotNull<Int, Int> { oldFailed[it] }.maxOrNull()
            if (inherited != null) {
                mappedFailed[index] = inherited
            }
        }
        val notes = listOf(
            "块大小由 $oldSize 变更为 $newSize：旧 ${oldCompleted.size} 个完成块按字节区间重映射，" +
                "${mappedCompleted.size} 个新块整段覆盖计入完成；失败块继承重叠旧块最高失败次数，" +
                "部分覆盖的旧完成块不计入新完成集",
        )
        return RemapOutcome(mappedCompleted, mappedFailed, notes)
    }

    /** 相邻大块连续失败达到阈值时建议降块；孤立单次失败不触发。 */
    private fun shouldReduceChunkSize(failed: Map<Int, Int>): Boolean {
        val heavy = failed.filterValues { it >= REDUCE_HEAVY_FAILS }.keys.sorted()
        if (heavy.size < REDUCE_RUN_LENGTH) return false
        var run = 1
        for (i in 1 until heavy.size) {
            run = if (heavy[i] == heavy[i - 1] + 1) run + 1 else 1
            if (run >= REDUCE_RUN_LENGTH) return true
        }
        return false
    }

    /** 块总数：总量按块大小向上取整；总量 >0、块大小 >0 已由闸口保证。 */
    private fun ceilChunkCount(total: Long, chunkSize: Long): Int =
        ((total + chunkSize - 1) / chunkSize).toInt()

    /** 单块长度：末块按总量截断，不计满块。 */
    private fun chunkLength(index: Int, chunkSize: Long, total: Long): Long {
        val start = index * chunkSize
        val end = minOf(start + chunkSize, total)
        return end - start
    }

    /** 整数除法向下取整（Long）；重映射算旧块区间边界用。 */
    private fun Math.floorDiv(value: Long, divisor: Long): Int = (value / divisor).toInt()

    /** 半进位四舍五入到 [PERCENT_DECIMALS] 位，钳在 [0, 100]；非收尾位置不顶满 100。 */
    private fun roundPercent(raw: Double, terminal: Boolean): Double {
        var factor = 1.0
        repeat(PERCENT_DECIMALS) { factor *= 10.0 }
        val scaled = raw * 100.0 * factor
        val rounded = floor(scaled + 0.5) / factor
        val clamped = rounded.coerceIn(0.0, 100.0)
        return if (!terminal && clamped >= 100.0) 99.99 else clamped
    }
}
