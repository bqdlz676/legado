package io.legado.app.core.dict

/**
 * 词库索引重建批次推进纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：整库索引重建按固定批量逐批提交，任一批失败即整体回滚并回报已提交批次数；
 * 本件把「校验入口、按批量切批、批次成功 / 失败回执迁移、重复提交挡回、整体回滚」这套规则
 * 收成无平台依赖的纯函数：同输入两次调用结论逐字段一致（幂等），不联网、不读时钟、不就地
 * 改写输入清单，可并发调用。模型与 sealed 结论在 [DictIndexRebuildState]。
 *
 * 〔迁移口径〕
 * 1. 计划入口 [planBatches] 先过全部校验闸，再把变更条目按固定批量切批；末批可不满、不补齐；
 * 2. [markBatch] 只受理 [DictIndexRebuildState.InProgress] 上的回执：成功批记入已提交，
 *    全部批次结算成功落 [DictIndexRebuildState.Completed]；任一批失败立即落
 *    [DictIndexRebuildState.RolledBack]，回报失败批次下标与回滚前已提交批次数；
 * 3. 同一批次重复提交、批次下标越界、在终态上再迁移，一律落 [DictIndexRebuildState.Rejected]，
 *    不改写既有状态；
 * 4. [rollback] 在进行中态主动触发整体回滚；已回滚态幂等原样返回；已完成 / 已拒绝态请求回滚
 *    被挡回；
 * 5. 批次与条目顺序沿用输入次序，不按键重排，不依赖 hash 序；阈值集中在
 *    [DictIndexRebuildLimits]。
 *
 * 〔分工边界〕本件只做重建批次推进与回滚口径；字节分片切分在 [DictSharder]，查词缓存决策在
 * [DictCachePolicy]；本件不引用上述既有件内部符号，不接查词链路与 ui 展示层。
 */
object DictIndexRebuilder {

    /**
     * 计划入口：校验条目清单并把变更条目切成批次，落 [DictIndexRebuildState.InProgress]；
     * 无变更条目时直接落 [DictIndexRebuildState.Completed]（0 批）；任一校验闸不过落
     * [DictIndexRebuildState.Rejected]。
     *
     * @param entries 待重建条目清单；顺序即切批顺序；空清单走拒绝态
     * @param batchSize 单批条目数；默认取 [DictIndexRebuildLimits.DEFAULT_BATCH_SIZE]，
     *        非正走拒绝态
     * @param maxBatches 允许产出的批次数上限；默认取 [DictIndexRebuildLimits.MAX_BATCH_COUNT]，
     *        超出走拒绝态并回报所需批次数
     * @param maxEntries 单次喂入条目数上限；默认取 [DictIndexRebuildLimits.MAX_ENTRY_COUNT]，
     *        超出走拒绝态
     * @return 四态之一：[DictIndexRebuildState.InProgress] / [DictIndexRebuildState.Completed] /
     *         [DictIndexRebuildState.Rejected]
     */
    fun planBatches(
        entries: List<DictIndexRebuildEntry>,
        batchSize: Int = DictIndexRebuildLimits.DEFAULT_BATCH_SIZE,
        maxBatches: Int = DictIndexRebuildLimits.MAX_BATCH_COUNT,
        maxEntries: Int = DictIndexRebuildLimits.MAX_ENTRY_COUNT,
    ): DictIndexRebuildState {
        // 闸一：条目为空。无条目可计划，不猜默认批次。
        if (entries.isEmpty()) {
            return DictIndexRebuildState.Rejected(
                reason = "条目清单为空：无条目可计划重建",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.EMPTY_ENTRIES,
                        index = null,
                        key = null,
                        reason = "条目数为 0",
                        requiredBatches = null,
                    ),
                ),
            )
        }

        // 闸二：批量非正。无合法切批口径，整批拒绝。
        if (batchSize <= 0) {
            return DictIndexRebuildState.Rejected(
                reason = "单批条目数非正：$batchSize，无合法切批口径",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.BATCH_SIZE_NON_POSITIVE,
                        index = null,
                        key = null,
                        reason = "批量 $batchSize ≤ 0",
                        requiredBatches = null,
                    ),
                ),
            )
        }

        // 闸三：条目数超上限。挡住整库直灌，交上游分批喂入。
        if (entries.size > maxEntries) {
            return DictIndexRebuildState.Rejected(
                reason = "条目数超上限：${entries.size} 条 > $maxEntries 条",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.ENTRY_COUNT_EXCEEDED,
                        index = null,
                        key = null,
                        reason = "条目数 ${entries.size}，超上限 $maxEntries",
                        requiredBatches = null,
                    ),
                ),
            )
        }

        // 闸四：空白键。逐条留痕序号与键，不猜默认键名。
        val blankOffenses = entries.mapNotNull { entry ->
            if (entry.key.isBlank()) {
                DictIndexRebuildOffense(
                    kind = DictIndexRebuildOffense.Kind.BLANK_KEY,
                    index = entry.seq,
                    key = entry.key,
                    reason = "条目键为空白串",
                    requiredBatches = null,
                )
            } else {
                null
            }
        }
        if (blankOffenses.isNotEmpty()) {
            return DictIndexRebuildState.Rejected(
                reason = "存在空白键条目：${blankOffenses.size} 条，整批拒绝",
                offenses = blankOffenses,
            )
        }

        // 闸五：重复键。按输入次序记录重复出现的条目，同一键只允许出现一次。
        val seen = LinkedHashSet<String>()
        val duplicateOffenses = entries.mapNotNull { entry ->
            if (!seen.add(entry.key)) {
                DictIndexRebuildOffense(
                    kind = DictIndexRebuildOffense.Kind.DUPLICATE_KEY,
                    index = entry.seq,
                    key = entry.key,
                    reason = "条目键「${entry.key}」重复出现",
                    requiredBatches = null,
                )
            } else {
                null
            }
        }
        if (duplicateOffenses.isNotEmpty()) {
            return DictIndexRebuildState.Rejected(
                reason = "存在重复键条目：${duplicateOffenses.size} 条，整批拒绝",
                offenses = duplicateOffenses,
            )
        }

        // 仅变更条目参与重建；未变更条目只计入输入总数，不占批次下标。
        val changed = entries.filter { it.changed }
        val submitted = DictIndexRebuildEvent.Submitted(
            entryCount = entries.size,
            changedCount = changed.size,
            batchSize = batchSize,
            plannedBatches = 0,
        )

        // 无变更条目：无需重建，直接落完成态（0 批 0 成功）。
        if (changed.isEmpty()) {
            return DictIndexRebuildState.Completed(
                totalBatchCount = 0,
                successCount = 0,
                totalEntries = entries.size,
                changedCount = 0,
                events = listOf(submitted),
            )
        }

        val batchCount = (changed.size + batchSize - 1) / batchSize

        // 闸六：批次数超上限。回报所需批次数（接受本批的最小上限），不静默合并尾批。
        if (batchCount > maxBatches) {
            return DictIndexRebuildState.Rejected(
                reason = "批次数超上限：$batchCount 批 > 上限 $maxBatches 批",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.BATCH_COUNT_EXCEEDED,
                        index = null,
                        key = null,
                        reason = "所需批次 $batchCount 批，超上限 $maxBatches 批；最小上限 ≥ $batchCount",
                        requiredBatches = batchCount,
                    ),
                ),
            )
        }

        val batches = buildBatches(changed.size, batchSize, batchCount)
        val events = listOf(
            submitted.copy(plannedBatches = batchCount),
        )
        val progress = DictIndexRebuildProgress(
            completedBatches = 0,
            succeededBatches = 0,
            failedBatchIndices = emptyList(),
            rolledBack = false,
        )
        return DictIndexRebuildState.InProgress(
            batches = batches,
            progress = progress,
            totalEntries = entries.size,
            changedCount = changed.size,
            settledBatchIndices = emptyList(),
            events = events,
        )
    }

    /**
     * 批次回执迁移入口：在进行中态上记录一批成功或失败；重复提交、下标越界、终态迁移被挡回。
     *
     * @param state 当前重建状态；仅 [DictIndexRebuildState.InProgress] 受理回执
     * @param batchIndex 回执批次下标（从 1 起）
     * @param success 本批是否成功提交；`false` 立即触发整体回滚
     * @return 迁移后状态：成功且全部结算落 [DictIndexRebuildState.Completed]；成功未结算完
     *         落 [DictIndexRebuildState.InProgress]；失败落 [DictIndexRebuildState.RolledBack]；
     *         非法迁移落 [DictIndexRebuildState.Rejected]
     */
    fun markBatch(
        state: DictIndexRebuildState,
        batchIndex: Int,
        success: Boolean,
    ): DictIndexRebuildState {
        if (state !is DictIndexRebuildState.InProgress) {
            return terminalReject(
                reason = "终态上不受理批次回执",
                kind = DictIndexRebuildOffense.Kind.TERMINAL_STATE_TRANSITION,
            )
        }

        if (batchIndex < 1 || batchIndex > state.batches.size) {
            return DictIndexRebuildState.Rejected(
                reason = "批次下标越界：$batchIndex，计划共 ${state.batches.size} 批",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.BATCH_INDEX_OUT_OF_RANGE,
                        index = batchIndex,
                        key = null,
                        reason = "下标 $batchIndex 不在 1..${state.batches.size} 区间",
                        requiredBatches = null,
                    ),
                ),
            )
        }

        if (batchIndex in state.settledBatchIndices) {
            return DictIndexRebuildState.Rejected(
                reason = "批次 $batchIndex 已结算，重复提交被拒绝",
                offenses = listOf(
                    DictIndexRebuildOffense(
                        kind = DictIndexRebuildOffense.Kind.DUPLICATE_BATCH_SUBMISSION,
                        index = batchIndex,
                        key = null,
                        reason = "批次 $batchIndex 已提交过回执，不受理第二次",
                        requiredBatches = null,
                    ),
                ),
            )
        }

        val batch = state.batches[batchIndex - 1]

        if (success) {
            val committed = state.progress.succeededBatches + 1
            val completed = state.progress.completedBatches + 1
            val events = state.events + DictIndexRebuildEvent.BatchCommitted(
                batchIndex = batchIndex,
                entryCount = batch.entryCount,
            )
            val settled = state.settledBatchIndices + batchIndex

            // 全部批次结算成功：落完成态，成功数与批次数一致。
            if (completed == state.batches.size) {
                return DictIndexRebuildState.Completed(
                    totalBatchCount = state.batches.size,
                    successCount = committed,
                    totalEntries = state.totalEntries,
                    changedCount = state.changedCount,
                    events = events,
                )
            }

            return DictIndexRebuildState.InProgress(
                batches = state.batches,
                progress = DictIndexRebuildProgress(
                    completedBatches = completed,
                    succeededBatches = committed,
                    failedBatchIndices = state.progress.failedBatchIndices,
                    rolledBack = false,
                ),
                totalEntries = state.totalEntries,
                changedCount = state.changedCount,
                settledBatchIndices = settled,
                events = events,
            )
        }

        // 任一批失败：立即整体回滚；已提交批次数为本批失败前成功结算的批次数。
        val committedBefore = state.progress.succeededBatches
        val events = state.events +
            DictIndexRebuildEvent.BatchFailed(batchIndex = batchIndex, entryCount = batch.entryCount) +
            DictIndexRebuildEvent.RolledBack(
                failedBatchIndex = batchIndex,
                committedBatchCount = committedBefore,
            )
        return DictIndexRebuildState.RolledBack(
            failedBatchIndex = batchIndex,
            committedBatchCount = committedBefore,
            totalBatchCount = state.batches.size,
            events = events,
        )
    }

    /**
     * 主动回滚入口：进行中态整体回滚，回报回滚前已提交批次数；已回滚态幂等原样返回；
     * 已完成 / 已拒绝态请求回滚被挡回。
     *
     * @param state 当前重建状态
     * @return [DictIndexRebuildState.RolledBack]（进行中态或已回滚态）；非法终态落
     *         [DictIndexRebuildState.Rejected]
     */
    fun rollback(state: DictIndexRebuildState): DictIndexRebuildState {
        return when (state) {
            is DictIndexRebuildState.InProgress -> {
                val committed = state.progress.succeededBatches
                val events = state.events + DictIndexRebuildEvent.RolledBack(
                    failedBatchIndex = null,
                    committedBatchCount = committed,
                )
                DictIndexRebuildState.RolledBack(
                    failedBatchIndex = null,
                    committedBatchCount = committed,
                    totalBatchCount = state.batches.size,
                    events = events,
                )
            }
            // 已回滚态：幂等原样返回，不重复记账。
            is DictIndexRebuildState.RolledBack -> state
            is DictIndexRebuildState.Completed -> terminalReject(
                reason = "已完成的重建不可再回滚",
                kind = DictIndexRebuildOffense.Kind.TERMINAL_STATE_TRANSITION,
            )
            is DictIndexRebuildState.Rejected -> state
        }
    }

    /** 按固定批量构建批次区间；末批可不满，不补齐；区间为变更条目清单上的 0 起含端点下标。 */
    private fun buildBatches(
        changedCount: Int,
        batchSize: Int,
        batchCount: Int,
    ): List<DictIndexRebuildBatch> {
        return (0 until batchCount).map { b ->
            val start = b * batchSize
            val end = minOf(start + batchSize, changedCount) - 1
            DictIndexRebuildBatch(
                index = b + 1,
                startIndex = start,
                endIndex = end,
                entryCount = end - start + 1,
            )
        }
    }

    /** 终态迁移被挡回的拒绝记录；定位不到具体批次，键为 `null`。 */
    private fun terminalReject(
        reason: String,
        kind: DictIndexRebuildOffense.Kind,
    ): DictIndexRebuildState.Rejected = DictIndexRebuildState.Rejected(
        reason = reason,
        offenses = listOf(
            DictIndexRebuildOffense(
                kind = kind,
                index = null,
                key = null,
                reason = reason,
                requiredBatches = null,
            ),
        ),
    )
}
