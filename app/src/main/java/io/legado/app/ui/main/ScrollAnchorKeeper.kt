package io.legado.app.ui.main

/**
 * 归约结果：接受携带新态；拒绝携带原因与拒绝前快照。
 *
 * 边界不返 null：调用方按 [Accepted] / [Rejected] 两态穷尽处理。
 */
sealed class AnchorKeeperResult {

    /** 事件被接受，[state] 为归约后的新快照。 */
    data class Accepted(val state: ScrollAnchorState) : AnchorKeeperResult()

    /** 事件被显式拒绝；[reason] 记录拒绝原因，[state] 为拒绝后快照（原样保留拒绝前状态）。 */
    data class Rejected(
        val reason: AnchorRejectReason,
        val state: ScrollAnchorState,
    ) : AnchorKeeperResult()
}

/**
 * 书架滚动锚点归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 存锚点：叠加上限 1 条，新存覆盖旧存；同一位置（索引 + 偏移均相同）重复存幂等；
 *  - 恢复命中：索引落在当前在册区间内进 [ScrollAnchorState.Restoring]；
 *  - 越界钳回：索引超末尾钳到末位并标 [AnchorClampReason.INDEX_AFTER_END]；
 *  - 数据变短：条目数较保存时下降，索引按新旧条数比例换算，换算后仍越界再截断末位，
 *    标 [AnchorClampReason.ITEMS_SHRANK]；
 *  - 回顶：回顶事件把旧锚点清空进 [ScrollAnchorState.Topping]，落地后回 [ScrollAnchorState.NoAnchor]，
 *    旧锚点不得回潮；
 *  - 非法输入（空书架 / 负偏移 / 负索引 / 保存越界 / 无锚点恢复）一律 [AnchorKeeperResult.Rejected]，
 *    状态不做静默降级。
 */
object ScrollAnchorKeeper {

    /**
     * 纯函数归约：[state] + [event] → 结果；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: ScrollAnchorState, event: ScrollAnchorEvent): AnchorKeeperResult = when (event) {
        is ScrollAnchorEvent.Save -> save(state, event)
        is ScrollAnchorEvent.Restore -> restore(state, event.itemCount)
        ScrollAnchorEvent.RestoreConfirmed -> confirmRestore(state)
        ScrollAnchorEvent.ScrollToTop -> scrollToTop(state)
        ScrollAnchorEvent.TopReached -> topReached(state)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(initial: ScrollAnchorState, events: List<ScrollAnchorEvent>): ScrollAnchorState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is AnchorKeeperResult.Accepted -> result.state
                is AnchorKeeperResult.Rejected -> result.state
            }
        }
        return current
    }

    /**
     * 存锚点：先校验合法性，再判幂等，最后覆盖旧存。
     *
     * 校验顺序：空书架 → 负偏移 → 负索引 → 保存越界；任一不过落 [AnchorKeeperResult.Rejected]，
     * 既有锚点不被改写。
     */
    private fun save(state: ScrollAnchorState, event: ScrollAnchorEvent.Save): AnchorKeeperResult {
        if (event.itemCount <= 0) {
            return AnchorKeeperResult.Rejected(AnchorRejectReason.EMPTY_SHELF, state)
        }
        if (event.offsetPixels < ScrollAnchorState.OFFSET_MIN_PIXELS) {
            return AnchorKeeperResult.Rejected(AnchorRejectReason.NEGATIVE_OFFSET, state)
        }
        if (event.firstVisibleIndex < 0) {
            return AnchorKeeperResult.Rejected(AnchorRejectReason.NEGATIVE_INDEX, state)
        }
        if (event.firstVisibleIndex >= event.itemCount) {
            return AnchorKeeperResult.Rejected(AnchorRejectReason.INDEX_AFTER_END_ON_SAVE, state)
        }

        val holder = currentHolder(state)
        if (holder != null &&
            holder.anchor.firstVisibleIndex == event.firstVisibleIndex &&
            holder.anchor.offsetPixels == event.offsetPixels
        ) {
            // 幂等：连续存同一位置，状态不改变（时间戳刷新与否由宿主决定，归约器不动锚点）。
            return AnchorKeeperResult.Accepted(state)
        }

        val anchor = ScrollAnchor(
            firstVisibleIndex = event.firstVisibleIndex,
            offsetPixels = event.offsetPixels,
            savedAtMillis = event.savedAtMillis,
        )
        return AnchorKeeperResult.Accepted(
            ScrollAnchorState.Saved(anchor = anchor, itemCountAtSave = event.itemCount),
        )
    }

    /**
     * 请求恢复：无锚点拒绝；空列表拒绝；条目数下降走比例钳回；索引越界钳到末位；命中进恢复中。
     */
    private fun restore(state: ScrollAnchorState, itemCount: Int): AnchorKeeperResult {
        val holder = currentHolder(state)
            ?: return AnchorKeeperResult.Rejected(AnchorRejectReason.NO_ANCHOR_TO_RESTORE, state)
        if (itemCount <= 0) {
            return AnchorKeeperResult.Rejected(AnchorRejectReason.EMPTY_SHELF, state)
        }

        val anchor = holder.anchor
        val oldCount = holder.itemCountAtSave

        if (itemCount < oldCount) {
            // 数据源变短：按新旧条数比例换算索引，再夹到 [0, itemCount - 1]，原因记 ITEMS_SHRANK。
            val scaled = proportionalIndex(
                oldIndex = anchor.firstVisibleIndex,
                oldCount = oldCount,
                newCount = itemCount,
            ).coerceIn(0, itemCount - 1)
            val clamped = anchor.copy(firstVisibleIndex = scaled)
            return AnchorKeeperResult.Accepted(
                ScrollAnchorState.RestoredClamped(
                    anchor = clamped,
                    reason = AnchorClampReason.ITEMS_SHRANK,
                    original = anchor,
                    itemCountAtSave = oldCount,
                ),
            )
        }

        if (anchor.firstVisibleIndex in 0 until itemCount) {
            return AnchorKeeperResult.Accepted(
                ScrollAnchorState.Restoring(anchor = anchor, itemCountAtSave = oldCount),
            )
        }

        // 条目数未降但索引漂移 / 被替换到末尾之后：钳到末位，原因记 INDEX_AFTER_END。
        val clamped = anchor.copy(firstVisibleIndex = itemCount - 1)
        return AnchorKeeperResult.Accepted(
            ScrollAnchorState.RestoredClamped(
                anchor = clamped,
                reason = AnchorClampReason.INDEX_AFTER_END,
                original = anchor,
                itemCountAtSave = oldCount,
            ),
        )
    }

    /** 落地确认：恢复中 / 钳回态收口回已存锚点态；其余态幂等放行。 */
    private fun confirmRestore(state: ScrollAnchorState): AnchorKeeperResult = when (state) {
        is ScrollAnchorState.Restoring ->
            AnchorKeeperResult.Accepted(
                ScrollAnchorState.Saved(anchor = state.anchor, itemCountAtSave = state.itemCountAtSave),
            )

        is ScrollAnchorState.RestoredClamped ->
            AnchorKeeperResult.Accepted(
                ScrollAnchorState.Saved(anchor = state.anchor, itemCountAtSave = state.itemCountAtSave),
            )

        else -> AnchorKeeperResult.Accepted(state)
    }

    /** 回顶：清空旧锚点进回顶中态；本态不携带锚点字段，旧位置不得保留。 */
    private fun scrollToTop(state: ScrollAnchorState): AnchorKeeperResult =
        AnchorKeeperResult.Accepted(ScrollAnchorState.Topping)

    /** 回顶落地：回顶中态收口无锚点；其余态（含已无锚点）幂等放行。 */
    private fun topReached(state: ScrollAnchorState): AnchorKeeperResult = when (state) {
        is ScrollAnchorState.Topping -> AnchorKeeperResult.Accepted(ScrollAnchorState.NoAnchor)
        else -> AnchorKeeperResult.Accepted(state)
    }

    /**
     * 取当前态所持锚点与保存时条数；无锚点态 / 回顶中态 / 拒绝态返回 null。
     *
     * 拒绝态的锚点在 [ScrollAnchorState.stateBefore]，恢复入口不把拒绝前位置当现役锚点。
     */
    private fun currentHolder(state: ScrollAnchorState): AnchorHolder? = when (state) {
        is ScrollAnchorState.Saved -> AnchorHolder(state.anchor, state.itemCountAtSave)
        is ScrollAnchorState.Restoring -> AnchorHolder(state.anchor, state.itemCountAtSave)
        is ScrollAnchorState.RestoredClamped -> AnchorHolder(state.anchor, state.itemCountAtSave)
        is ScrollAnchorState.NoAnchor,
        is ScrollAnchorState.Topping,
        is ScrollAnchorState.Rejected -> null
    }

    /**
     * 变短比例换算：新索引 = 旧索引 × 新条数 / 旧条数（整数向下取整）。
     *
     * 兜底策略：规格切片-10 未给条目删改后的锚点重映射口径；core `ShelfReducer` 按书 id
     * 重映射，本 ui 层无 id 可用，只按位置比例近似，换算后越界仍由调用方截断到末位。
     */
    private fun proportionalIndex(oldIndex: Int, oldCount: Int, newCount: Int): Int =
        if (oldCount <= 0 || oldIndex <= 0) {
            0
        } else {
            oldIndex * newCount / oldCount
        }

    /** 现役锚点持有者内部结构：归约器私有，不外露给宿主。 */
    private data class AnchorHolder(
        val anchor: ScrollAnchor,
        val itemCountAtSave: Int,
    )
}
