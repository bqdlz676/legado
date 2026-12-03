package io.legado.app.ui.card

/**
 * WB106 · 卡片正文折叠 / 展开归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 绑定：卡 id 空白 / 总行数为负 / 折叠行数 ≤0 显式拒绝并保留前快照；合法时总行数严格大于阈值落折叠，
 *    否则落无需折叠；
 *  - 展开：折叠态转展开并回报隐藏行数；已展开态重复展开幂等；无需折叠态不变；
 *  - 收起：展开态回原可见行数折叠态；已折叠 / 无需折叠态不变；
 *  - 幂等：同输入同态归约结果逐字段一致；结果不依赖集合遍历序与 hashCode 序；
 *  - 不串卡：每张卡由各自快照归约，状态携卡 id，跨卡事件不互相改写。
 */
object CardFoldMachine {

    /** 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。 */
    fun reduce(state: CardFoldState, event: CardFoldEvent): CardFoldState = when (event) {
        is CardFoldEvent.Bind -> onBind(state, event)
        CardFoldEvent.Expand -> onExpand(state)
        CardFoldEvent.Collapse -> onCollapse(state)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态并保留前快照，继续喂后续事件；空序列原样返回 [initial]，
     * 便于宿主滚动后回放事件日志与单测空序列边界。
     */
    fun reduceAll(initial: CardFoldState, events: List<CardFoldEvent>): CardFoldState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /** 批量展开：按输入列表逐卡归约 Expand，输出顺序与输入一致；不依赖 Map 遍历序。 */
    fun expandAll(states: List<CardFoldState>): List<CardFoldState> =
        states.map { reduce(it, CardFoldEvent.Expand) }

    /** 绑定主流程：校验 → 超阈值折叠 / 未达阈值无需折叠；非法输入落拒绝态且不改写前快照。 */
    private fun onBind(state: CardFoldState, event: CardFoldEvent.Bind): CardFoldState {
        validate(event, state)?.let { return it }
        val hidden = event.totalLines - event.foldLines
        return if (event.totalLines > event.foldLines) {
            CardFoldState.Folded(
                cardId = event.cardId,
                totalLines = event.totalLines,
                visibleLines = event.foldLines,
                hiddenLines = hidden,
                foldLines = event.foldLines,
            )
        } else {
            CardFoldState.NoFold(
                cardId = event.cardId,
                totalLines = event.totalLines,
                foldLines = event.foldLines,
            )
        }
    }

    /** 展开主流程：折叠态转展开并保留隐藏行数；已展开 / 无需折叠态原样返回；拒绝态回退前快照。 */
    private fun onExpand(state: CardFoldState): CardFoldState {
        return when (val base = unwrap(state)) {
            is CardFoldState.Folded -> CardFoldState.Expanded(
                cardId = base.cardId,
                totalLines = base.totalLines,
                hiddenLines = base.hiddenLines,
                foldLines = base.foldLines,
            )
            is CardFoldState.Expanded -> base
            is CardFoldState.NoFold -> base
            else -> state
        }
    }

    /** 收起主流程：展开态按原阈值回折叠态；已折叠 / 无需折叠态原样返回；拒绝态回退前快照。 */
    private fun onCollapse(state: CardFoldState): CardFoldState {
        return when (val base = unwrap(state)) {
            is CardFoldState.Expanded -> CardFoldState.Folded(
                cardId = base.cardId,
                totalLines = base.totalLines,
                visibleLines = base.foldLines,
                hiddenLines = base.hiddenLines,
                foldLines = base.foldLines,
            )
            is CardFoldState.Folded -> base
            is CardFoldState.NoFold -> base
            else -> state
        }
    }

    /**
     * 输入校验：先判卡 id 空白，再判总行数为负，最后判折叠行数非正；通过返回 null。
     * 校验失败落 [CardFoldState.Rejected]，携带原因码与非空定位说明，前快照原样保留。
     */
    private fun validate(
        event: CardFoldEvent.Bind,
        state: CardFoldState,
    ): CardFoldState.Rejected? {
        val base = unwrap(state)
        if (event.cardId.isBlank()) {
            return CardFoldState.Rejected(
                reason = CardFoldRejectReason.BLANK_CARD_ID,
                detail = "卡 id 为空白（长度 ${event.cardId.length}），无法按卡稳定归位",
                stateBefore = base,
            )
        }
        if (event.totalLines < 0) {
            return CardFoldState.Rejected(
                reason = CardFoldRejectReason.NEGATIVE_TOTAL_LINES,
                detail = "正文总行数为负：${event.totalLines}；行数须为非负计数",
                stateBefore = base,
            )
        }
        if (event.foldLines <= 0) {
            return CardFoldState.Rejected(
                reason = CardFoldRejectReason.NON_POSITIVE_FOLD_LINES,
                detail = "折叠可见行数非正：${event.foldLines}；可见行数须为正整数",
                stateBefore = base,
            )
        }
        return null
    }

    /** 取拒绝前快照：拒绝态回退到 stateBefore 继续归约，无前快照时返回自身；其余态原样返回。 */
    private fun unwrap(state: CardFoldState): CardFoldState =
        if (state is CardFoldState.Rejected) state.stateBefore ?: state else state
}
