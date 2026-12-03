package io.legado.app.ui.replace

/**
 * 批量替换执行计划纯函数：按章切块、回滚点推进 / 回退、状态迁移规则（[ReplaceBatchState] 六态 × [ReplaceBatchEvent] 四类）。
 *
 * 为什么存在：把「提交条目 → 校验切块 → 逐块成功推进回滚点 → 某块失败回退上一回滚点」的编排规则
 * 从 ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态、不回写输入条目，可在单测里逐分支推演。切块顺序只按（章下标，同章序号）排定，
 * 不依赖 hash 序或输入遍历的偶然次序。
 *
 * 〔规划口径〕
 * - 空条目清单 → [ReplaceBatchState.Rejected] 原因 [BatchRejectReason.EMPTY_BLOCK_SET]；
 * - 任一处数为负 → 原因 [BatchRejectReason.NEGATIVE_REPLACEMENT_COUNT]，不按 0 兜底；
 * - 同（章下标，序号）重复入块 → 原因 [BatchRejectReason.DUPLICATE_CHAPTER_ORDINAL]，不静默合并；
 * - 单块处数超 [ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS] → 同章续序号再拆分，处数总和守恒；
 * - 拆分后总块数超 [ReplaceBatchLimits.MAX_CHUNK_COUNT] → 原因 [BatchRejectReason.TOO_MANY_CHUNKS]，不截断后段；
 * - 块成功 → 追加回滚点并推进累计处数；块失败 → 回退上一回滚点，首块失败回到起点（点下标 -1）。
 *
 * 〔纯度边界〕本件只做计划编排与进度 / 回滚计算；不执行真正的正文替换、不接导出、不碰 Compose 与
 * 持久化。预览归类归 [ReplacePreviewReducer]，规则冲突裁决归 [ReplaceRuleArbiter]，本件不引用其符号。
 */
object ReplaceBatchPlanner {

    /**
     * 规划入口：纯函数，校验条目并按章切块，输出已规划态或显式拒绝态；不修改入参条目清单。
     *
     * @param entries 待规划条目（只读）
     * @return 已规划态携带分块清单与总处数；任一校验不过则为带原因码的拒绝态
     */
    fun plan(entries: List<BatchEntry>): ReplaceBatchState {
        val emptyReject = rejectIfEmpty(entries)
        if (emptyReject != null) return emptyReject

        val negativeEntry = entries.firstOrNull { it.replacements < 0 }
        if (negativeEntry != null) {
            return ReplaceBatchState.Rejected(
                reason = BatchRejectReason.NEGATIVE_REPLACEMENT_COUNT,
                detail = "章 ${negativeEntry.chapterIndex} 序号 ${negativeEntry.ordinal} 处数为 ${negativeEntry.replacements}",
            )
        }

        val duplicate = findDuplicate(entries)
        if (duplicate != null) {
            return ReplaceBatchState.Rejected(
                reason = BatchRejectReason.DUPLICATE_CHAPTER_ORDINAL,
                detail = "章 ${duplicate.chapterIndex} 序号 ${duplicate.ordinal} 重复入块",
            )
        }

        val ordered = entries.sortedWith(compareBy({ it.chapterIndex }, { it.ordinal }))
        val chunks = ordered.flatMap { splitEntry(it) }
        if (chunks.size > ReplaceBatchLimits.MAX_CHUNK_COUNT) {
            return ReplaceBatchState.Rejected(
                reason = BatchRejectReason.TOO_MANY_CHUNKS,
                detail = "拆分后 ${chunks.size} 块，超上限 ${ReplaceBatchLimits.MAX_CHUNK_COUNT}",
            )
        }

        val total = entries.sumOf { it.replacements }
        return ReplaceBatchState.Planned(chunks = chunks, totalReplacements = total)
    }

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；非可执行态收到成功 / 失败事件时原样保留当前态
     */
    fun reduce(
        state: ReplaceBatchState,
        event: ReplaceBatchEvent,
    ): ReplaceBatchState = when (event) {
        is ReplaceBatchEvent.PlanRequested -> plan(event.entries)
        is ReplaceBatchEvent.ChunkSucceeded -> onChunkSucceeded(state, event.chunkIndex)
        is ReplaceBatchEvent.ChunkFailed -> onChunkFailed(state, event.chunkIndex)
        is ReplaceBatchEvent.Reset -> ReplaceBatchState.Idle
    }

    /**
     * 块成功推进：追加回滚点、累计处数加上本块；末块成功进入已完成态；回滚后重试从回滚点续跑。
     *
     * @param state 当前状态
     * @param chunkIndex 成功块在计划序中的下标
     * @return 推进后的执行中态或已完成态；不可执行态原样返回
     */
    fun onChunkSucceeded(
        state: ReplaceBatchState,
        chunkIndex: Int,
    ): ReplaceBatchState {
        val chunks = chunksOf(state) ?: return state
        if (chunkIndex !in chunks.indices) return state

        val restoredBase = baseAfterRollback(state)
        val appliedUpTo = cumulative(chunks, chunkIndex)
        val points = pointsUpTo(chunks, chunkIndex)
        val completed = chunkIndex + 1

        if (restoredBase != null && chunkIndex <= restoredBase.chunkIndex) {
            return state
        }
        return if (completed == chunks.size) {
            ReplaceBatchState.Completed(chunkCount = chunks.size, appliedCount = appliedUpTo)
        } else {
            ReplaceBatchState.Running(
                completedChunks = completed,
                appliedCount = appliedUpTo,
                points = points,
                chunks = chunks,
            )
        }
    }

    /**
     * 块失败回退：回到上一回滚点并把已完成数恢复到该点累计值；首块失败无可回退时回到起点。
     *
     * @param state 当前状态
     * @param chunkIndex 失败块在计划序中的下标
     * @return 已回滚态携带回滚点下标与恢复处数；不可执行态原样返回
     */
    fun onChunkFailed(
        state: ReplaceBatchState,
        chunkIndex: Int,
    ): ReplaceBatchState {
        val chunks = chunksOf(state) ?: return state
        if (chunkIndex !in chunks.indices) return state

        val priorPoint = when (state) {
            is ReplaceBatchState.Running -> state.points.lastOrNull()
            is ReplaceBatchState.RolledBack ->
                RollbackPoint(chunkIndex = state.pointIndex, appliedCount = state.restoredCount)
            else -> null
        }

        return if (priorPoint == null || priorPoint.chunkIndex < 0) {
            ReplaceBatchState.RolledBack(
                pointIndex = -1,
                restoredCount = 0,
                failedChunkIndex = chunkIndex,
                chunks = chunks,
            )
        } else {
            ReplaceBatchState.RolledBack(
                pointIndex = priorPoint.chunkIndex,
                restoredCount = priorPoint.appliedCount,
                failedChunkIndex = chunkIndex,
                chunks = chunks,
            )
        }
    }

    /**
     * 空清单校验：条目为空集时返回拒绝态，否则返回 `null` 交后续校验。
     */
    private fun rejectIfEmpty(entries: List<BatchEntry>): ReplaceBatchState.Rejected? {
        if (entries.isEmpty()) {
            return ReplaceBatchState.Rejected(
                reason = BatchRejectReason.EMPTY_BLOCK_SET,
                detail = "待规划条目为空集",
            )
        }
        return null
    }

    /**
     * 重复入块校验：返回首个同（章下标，序号）重复的条目；无重复返回 `null`。
     */
    private fun findDuplicate(entries: List<BatchEntry>): BatchEntry? {
        val seen = HashSet<Pair<Int, Int>>()
        return entries.firstOrNull { !seen.add(it.chapterIndex to it.ordinal) }
    }

    /**
     * 单块拆分：处数未超上限原样成块；超限则按上限切成同章连续序号的多块，处数总和不变。
     */
    private fun splitEntry(entry: BatchEntry): List<ReplaceChunk> {
        if (entry.replacements <= ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS) {
            return listOf(ReplaceChunk(entry.chapterIndex, entry.ordinal, entry.replacements))
        }
        val chunks = mutableListOf<ReplaceChunk>()
        var remaining = entry.replacements
        var ordinal = entry.ordinal
        while (remaining > 0) {
            val take = minOf(ReplaceBatchLimits.MAX_CHUNK_REPLACEMENTS, remaining)
            chunks.add(ReplaceChunk(entry.chapterIndex, ordinal, take))
            remaining -= take
            ordinal += 1
        }
        return chunks
    }

    /**
     * 累计处数：从首块加到下标 [upToInclusive]（含）；越界返回 0。
     */
    private fun cumulative(chunks: List<ReplaceChunk>, upToInclusive: Int): Int {
        if (upToInclusive < 0) return 0
        return chunks.subList(0, minOf(upToInclusive + 1, chunks.size)).sumOf { it.replacements }
    }

    /**
     * 回滚点链：逐块记录截至各块的累计处数，尾点即最近可回退位置。
     */
    private fun pointsUpTo(
        chunks: List<ReplaceChunk>,
        upToInclusive: Int,
    ): List<RollbackPoint> {
        val points = mutableListOf<RollbackPoint>()
        var running = 0
        for (index in 0..upToInclusive.coerceAtMost(chunks.lastIndex)) {
            running += chunks[index].replacements
            points.add(RollbackPoint(chunkIndex = index, appliedCount = running))
        }
        return points
    }

    /**
     * 取状态内携带的计划块清单；无清单的状态（空闲 / 拒绝 / 已完成）返回 `null`。
     */
    private fun chunksOf(state: ReplaceBatchState): List<ReplaceChunk>? = when (state) {
        is ReplaceBatchState.Planned -> state.chunks
        is ReplaceBatchState.Running -> state.chunks
        is ReplaceBatchState.RolledBack -> state.chunks
        else -> null
    }

    /**
     * 回滚态的基线回滚点；非回滚态返回 `null`，供重试时判断续跑位置。
     */
    private fun baseAfterRollback(state: ReplaceBatchState): RollbackPoint? = when (state) {
        is ReplaceBatchState.RolledBack ->
            RollbackPoint(chunkIndex = state.pointIndex, appliedCount = state.restoredCount)
        else -> null
    }
}
