package io.legado.app.ui.imports

/**
 * 书源导入去重与合法字段校验纯函数裁决器（[ImportDedupeState] 两态 × [ImportEntryVerdict]
 * 三分支）。
 *
 * 为什么存在：把「逐条字段校验、同名同源去重保留最新、新条目 / 覆盖候选分类、部分失败仍
 * 提交成功项」的规则从 ViewModel / DB 链路抽成无状态纯函数：同一 `(existingKeys, entries)`
 * 两次调用结论逐字段一致；不联网、不读时钟、不持有可变台账，可在单测里逐分支推演。
 * 条目快照不可变，每次裁决产出新清单，不改入参。
 *
 * 〔裁决口径〕
 * - 守卫序：空批次整批拒绝；条目数超 [ImportDedupeLimits.MAX_BATCH_SIZE] 整批拒绝，
 *   不逐条落地、不静默截断。
 * - 单条校验序（确定序，先判类型错，再判键空白、名空白、时间戳非法）：任一不合法即落
 *   [ImportEntryVerdict.Rejected]，不中断、不影响其他条目。
 * - 批内同名同源：按地址分组，组内保留更新时间戳最新一条；并列时取首现条目，单遍扫描可复现；
 *   其余同键条目落 [ImportEntryRejectReason.DUP_IN_BATCH]。
 * - 同名不同源：名同而地址不同分属不同键，各自独立接受，互不顶替。
 * - 存量匹配：地址命中存量键集合落 [ImportEntryVerdict.AcceptedUpdate]，否则落
 *   [ImportEntryVerdict.AcceptedNew]；存量时间戳与导入条目的新旧最终比对归接线层读库，
 *   本件只吃键集合，不读 DB。
 * - 部分失败：合法条目不被非法条目拖垮；接受项与拒绝项分别入计划，全部非法才整批拒绝。
 */
object ImportDedupeResolver {

    /**
     * 裁决入口：纯函数，返回批量裁决状态；不修改入参条目列表与键集合。
     *
     * @param existingKeys 存量书源地址键集合（只读；本件不回写）
     * @param entries 待导入条目批次（顺序原样保留到接受 / 拒绝清单）
     * @return 去重计划（含接受项与拒绝项）或整批拒绝状态
     */
    fun resolve(
        existingKeys: Set<String>,
        entries: List<ImportSourceEntry>,
    ): ImportDedupeState {
        if (entries.isEmpty()) {
            return ImportDedupeState.Rejected(
                reason = ImportBatchRejectReason.EMPTY_BATCH,
                reasonText = "导入批次为空，未产生任何去重计划",
            )
        }
        if (entries.size > ImportDedupeLimits.MAX_BATCH_SIZE) {
            return ImportDedupeState.Rejected(
                reason = ImportBatchRejectReason.BATCH_LIMIT,
                reasonText = "批量条目数 ${entries.size} 超上限 " +
                    "${ImportDedupeLimits.MAX_BATCH_SIZE}，整批未落地",
            )
        }

        val validated = entries.mapIndexed { index, entry -> validate(index, entry) }
        val hardRejected = validated.filterIsInstance<ImportEntryVerdict.Rejected>()
        val validCandidates = validated.filterNot { it is ImportEntryVerdict.Rejected }

        val kept = keepLatestByUrl(validCandidates)
        val keptIndexes = kept.map { it.index }.toSet()
        val dupRejected = validCandidates
            .filterNot { candidate -> candidate.index in keptIndexes }
            .map { candidate ->
                ImportEntryVerdict.Rejected(
                    index = candidate.index,
                    entry = candidate.entry,
                    reason = ImportEntryRejectReason.DUP_IN_BATCH,
                    reasonText = "批内同名同源重复，保留更新时间戳最新的一条",
                )
            }

        val allRejected = (hardRejected + dupRejected).sortedBy { it.index }
        if (kept.isEmpty()) {
            return ImportDedupeState.Rejected(
                reason = ImportBatchRejectReason.ALL_ENTRIES_INVALID,
                reasonText = "批次内全部条目被拒绝，无成功项可提交",
                rejected = allRejected,
            )
        }

        val accepted = kept.map { candidate -> classifyExisting(candidate, existingKeys) }
        return ImportDedupeState.Planned(
            plan = ImportDedupePlan(accepted = accepted, rejected = allRejected),
        )
    }

    /**
     * 单条校验：按确定序判类型错、键空白、名空白、时间戳非法；全部通过返回候选接受态。
     */
    private fun validate(index: Int, entry: ImportSourceEntry): ImportEntryVerdict {
        if (entry.mismatchedField.isNotEmpty()) {
            return ImportEntryVerdict.Rejected(
                index = index,
                entry = entry,
                reason = ImportEntryRejectReason.FIELD_TYPE_MISMATCH,
                reasonText = "字段 ${entry.mismatchedField} 类型不符，未纳入导入",
            )
        }
        if (entry.sourceUrl.isBlank()) {
            return ImportEntryVerdict.Rejected(
                index = index,
                entry = entry,
                reason = ImportEntryRejectReason.BLANK_SOURCE_KEY,
                reasonText = "书源地址为空白串，未纳入导入",
            )
        }
        if (entry.sourceName.isBlank()) {
            return ImportEntryVerdict.Rejected(
                index = index,
                entry = entry,
                reason = ImportEntryRejectReason.BLANK_SOURCE_NAME,
                reasonText = "书源名为空白串，未纳入导入",
            )
        }
        if (entry.lastUpdateTime < 0L) {
            return ImportEntryVerdict.Rejected(
                index = index,
                entry = entry,
                reason = ImportEntryRejectReason.INVALID_TIMESTAMP,
                reasonText = "更新时间戳非法：${entry.lastUpdateTime}",
            )
        }
        return ImportEntryVerdict.AcceptedNew(index = index, entry = entry)
    }

    /**
     * 批内按地址分组保留最新：时间戳大者留；并列取首现条目（不被后到的并列条目覆盖）。
     * 返回清单保持批次原始顺序。
     */
    private fun keepLatestByUrl(
        candidates: List<ImportEntryVerdict>,
    ): List<ImportEntryVerdict> {
        val bestByUrl = linkedMapOf<String, ImportEntryVerdict>()
        candidates.forEach { candidate ->
            val current = bestByUrl[candidate.entry.sourceUrl]
            if (current == null || candidate.entry.lastUpdateTime > current.entry.lastUpdateTime) {
                bestByUrl[candidate.entry.sourceUrl] = candidate
            }
        }
        return bestByUrl.values.toList()
    }

    /** 按存量键集合把保留候选分类为新条目或同名同源更新候选。 */
    private fun classifyExisting(
        candidate: ImportEntryVerdict,
        existingKeys: Set<String>,
    ): ImportEntryVerdict = if (existingKeys.contains(candidate.entry.sourceUrl)) {
        ImportEntryVerdict.AcceptedUpdate(index = candidate.index, entry = candidate.entry)
    } else {
        ImportEntryVerdict.AcceptedNew(index = candidate.index, entry = candidate.entry)
    }
}
