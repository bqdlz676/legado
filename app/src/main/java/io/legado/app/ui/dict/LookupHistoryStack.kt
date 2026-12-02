package io.legado.app.ui.dict

/**
 * 词条导航历史环形栈纯函数（[LookupHistoryState] 四态 × [LookupHistoryEvent] 四类）。
 *
 * 为什么存在：把「压栈去重 → 超深覆盖最旧 → 回退 / 前进游标 → 回退后再查截断前向」的迁移
 * 规则从 ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、
 * 不读时钟、不持有可变状态，可在单测里逐分支推演。空词、超长、当前词重复显式拒绝并留快照；
 * 导航到边界不越界、不抛异常、不静默兜底。
 *
 * 〔迁移口径〕
 * - 压栈前先归一：裁首尾空白、内部连续空白压成单个空格；归一后为空落 [LookupHistoryState.Rejected]
 *   （[LookupHistoryRejectReason.EMPTY]），不发查词、不入栈；
 * - 归一后长度超 [LookupHistoryLimits.MAX_WORD_LENGTH] 落拒绝（TOO_LONG），不静默截断；
 * - 与当前游标词条完全相同 → 拒绝（DUPLICATE），幂等无操作；词在更旧段出现过 → 移出旧位、
 *   移到栈顶，不重复入栈；
 * - 游标未在栈顶时压栈：先截断前向历史（当前词条及更旧段保留，更新段丢弃），再压新词到顶；
 * - 栈深超 [LookupHistoryLimits.MAX_DEPTH]：环形丢弃最旧条目（列表末位），不丢中间段；
 * - 压栈后游标恒指栈顶（下标 0）；回退游标 +1（向更旧），前进游标 -1（向更新），到边界钳住；
 * - 全量清空回 [LookupHistoryState.Empty]；重复清空幂等。
 *
 * 〔归一分工〕本件只做导航历史所需的表层空白折叠；全角 / 繁简 / 异体归一归 WB03
 * [DictLookupReducer.normalizeQuery]，本件不引用其字符表，避免两套字表并存（W22）。
 */
object LookupHistoryStack {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前历史态
     * @param event 待处理事件
     * @return 迁移后的状态；导航到边界 / 拒绝时按对应分支落态，旧快照随拒绝态保留
     */
    fun reduce(state: LookupHistoryState, event: LookupHistoryEvent): LookupHistoryState = when (event) {
        is LookupHistoryEvent.Push -> onPush(state, event.word)
        is LookupHistoryEvent.Back -> onBack(state)
        is LookupHistoryEvent.Forward -> onForward(state)
        is LookupHistoryEvent.Clear -> LookupHistoryState.Empty
    }

    /**
     * 压栈：空词 / 超长 / 当前词重复显式拒绝；其余截断前向、去重移顶、超深丢最旧，游标指顶。
     */
    private fun onPush(state: LookupHistoryState, raw: String): LookupHistoryState {
        val word = normalize(raw)
        if (word.isEmpty()) {
            return reject(state, raw, LookupHistoryRejectReason.EMPTY, "词条为空，不入栈")
        }
        if (word.length > LookupHistoryLimits.MAX_WORD_LENGTH) {
            return reject(
                state,
                raw,
                LookupHistoryRejectReason.TOO_LONG,
                "词条 ${word.length} 字符，超上限 ${LookupHistoryLimits.MAX_WORD_LENGTH}",
            )
        }
        val entries = state.entries
        val cursor = state.cursor
        if (cursor >= 0 && cursor < entries.size && entries[cursor] == word) {
            return reject(
                state,
                raw,
                LookupHistoryRejectReason.DUPLICATE,
                "词条「$word」已是当前历史，不重复入栈",
            )
        }
        // 截断前向历史：保留当前词条及更旧段（下标 ≥ cursor），更新段在压新词前丢弃。
        val retained = if (cursor > 0 && cursor < entries.size) {
            entries.subList(cursor, entries.size)
        } else {
            entries
        }
        // 去重：词在更旧段出现过则移出旧位再压顶，栈内不存同词两条。
        val deduped = retained.filterNot { it == word }
        val pushed = listOf(word) + deduped
        val trimmed = if (pushed.size > LookupHistoryLimits.MAX_DEPTH) {
            pushed.subList(0, LookupHistoryLimits.MAX_DEPTH)
        } else {
            pushed
        }
        return classify(trimmed, cursor = 0)
    }

    /** 回退：空栈 / 已在最旧一条则原样保留；否则游标向更旧方向 +1，条目不动。 */
    private fun onBack(state: LookupHistoryState): LookupHistoryState {
        val entries = state.entries
        if (entries.isEmpty() || state.cursor < 0) return state
        if (state.cursor >= entries.lastIndex) return state
        return classify(entries, state.cursor + 1)
    }

    /** 前进：空栈 / 已在栈顶则原样保留；否则游标向更新方向 -1，条目不动。 */
    private fun onForward(state: LookupHistoryState): LookupHistoryState {
        val entries = state.entries
        if (entries.isEmpty() || state.cursor <= 0) return state
        return classify(entries, state.cursor - 1)
    }

    /**
     * 按条目数归类目标态：空表回 [LookupHistoryState.Empty]；达到深度上限落
     * [LookupHistoryState.Full]；其余落 [LookupHistoryState.Active]。
     */
    private fun classify(entries: List<String>, cursor: Int): LookupHistoryState = when {
        entries.isEmpty() -> LookupHistoryState.Empty
        entries.size >= LookupHistoryLimits.MAX_DEPTH -> LookupHistoryState.Full(entries, cursor)
        else -> LookupHistoryState.Active(entries, cursor)
    }

    /** 拒绝态构造：拒绝前快照回读（若当前已是拒绝态，继续回读其前一快照，不叠拒态）。 */
    private fun reject(
        state: LookupHistoryState,
        raw: String,
        reason: LookupHistoryRejectReason,
        message: String,
    ): LookupHistoryState.Rejected {
        val snapshot = if (state is LookupHistoryState.Rejected) state.previous else state
        return LookupHistoryState.Rejected(
            rejectedWord = raw,
            reason = reason,
            reasonMessage = message,
            previous = snapshot,
        )
    }

    /**
     * 表层空白归一：裁首尾空白，内部连续空白压成单个空格；不做全角 / 繁简 / 大小写折叠。
     * 归一结果为空串表示输入全空白。
     */
    private fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")
}
