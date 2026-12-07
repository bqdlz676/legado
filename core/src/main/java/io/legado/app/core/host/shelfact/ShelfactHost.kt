package io.legado.app.core.host.shelfact

/**
 * 书架操作可用性装配器（纯 JVM，可单测）。
 *
 * 职责：接收 [ShelfactEvent]，按选中数量与书状态计算删除 / 移动 / 缓存 / 摘缓存 / 已读
 * 五个动作的闸口可用性与禁用原因，产出不可变 [ShelfactState] 与显式 [ActStage]。
 *
 * 判据口径：
 * - 判据①：删除 / 移动在空选时禁用，原因为空选；
 * - 判据②：缓存动作在尚有未缓存书时可用，全部已缓存则禁用；
 * - 判据③：摘缓存在尚有已缓存书时可用，一本未缓存则禁用；
 * - 判据④：标记已读在尚有未读书时可用，全部已读则禁用；
 * - 判据⑤：选中数量为负或超出书目数记非法，落 Failed；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class ShelfactHost {

    /** 当前可用性快照（不可变，外部只读）。 */
    var state: ShelfactState = emptyState()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ActStage = ActStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ActMark = ActMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfactStats = ShelfactStats.Empty
        private set

    /** 是否出现过非法选中数量；一旦出现落 Failed。 */
    private var invalidSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: ShelfactEvent): ShelfactState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfactEvent.SelectionReady -> onSelectionReady(event.books, event.selectedCount)
            is ShelfactEvent.Reset -> onReset()
        }
    }

    private fun onSelectionReady(books: List<ShelfActBook>, selectedCount: Int): ShelfactState {
        // 判据⑤：数量非法直接落 Failed，不产出闸口。
        if (selectedCount < 0 || selectedCount > books.size) {
            invalidSeen = true
            lastMark = ActMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            refreshStage()
            return state
        }
        val gates = buildGates(books, selectedCount)
        val disabled = gates.count { !it.enabled }
        state = ShelfactState(selectedCount = selectedCount, books = books, gates = gates)
        lastMark = markOf(gates, selectedCount)
        stats = stats.copy(
            disabledCount = stats.disabledCount + disabled,
            emptySelectionCount = stats.emptySelectionCount + if (selectedCount == 0) 1 else 0,
            allCachedCount = stats.allCachedCount + gates.count {
                it.action == ShelfAction.CACHE && !it.enabled && it.reason == REASON_ALL_CACHED
            },
            noneCachedCount = stats.noneCachedCount + gates.count {
                it.action == ShelfAction.UNCACHE && !it.enabled && it.reason == REASON_NONE_CACHED
            },
            allReadCount = stats.allReadCount + gates.count {
                it.action == ShelfAction.MARK_READ && !it.enabled && it.reason == REASON_ALL_READ
            },
        )
        refreshStage()
        return state
    }

    private fun buildGates(books: List<ShelfActBook>, selectedCount: Int): List<ActionGate> {
        val nonEmpty = selectedCount >= 1
        val anyUncached = books.any { !it.cached }
        val anyCached = books.any { it.cached }
        val anyUnread = books.any { !it.read }
        val gates = ArrayList<ActionGate>(5)
        gates.add(ActionGate(ShelfAction.DELETE, enabled = nonEmpty, reason = reasonFor(nonEmpty, REASON_EMPTY_SELECTION)))
        gates.add(ActionGate(ShelfAction.MOVE, enabled = nonEmpty, reason = reasonFor(nonEmpty, REASON_EMPTY_SELECTION)))
        gates.add(
            ActionGate(
                ShelfAction.CACHE,
                enabled = nonEmpty && anyUncached,
                reason = when {
                    !nonEmpty -> REASON_EMPTY_SELECTION
                    else -> REASON_ALL_CACHED
                },
            ),
        )
        gates.add(
            ActionGate(
                ShelfAction.UNCACHE,
                enabled = nonEmpty && anyCached,
                reason = when {
                    !nonEmpty -> REASON_EMPTY_SELECTION
                    else -> REASON_NONE_CACHED
                },
            ),
        )
        gates.add(
            ActionGate(
                ShelfAction.MARK_READ,
                enabled = nonEmpty && anyUnread,
                reason = when {
                    !nonEmpty -> REASON_EMPTY_SELECTION
                    else -> REASON_ALL_READ
                },
            ),
        )
        return gates
    }

    private fun reasonFor(enabled: Boolean, disabledReason: String): String = if (enabled) "" else disabledReason

    private fun markOf(gates: List<ActionGate>, selectedCount: Int): ActMark {
        if (selectedCount == 0) return ActMark.EMPTY_SELECTION
        val cacheGate = gates.first { it.action == ShelfAction.CACHE }
        if (!cacheGate.enabled) return ActMark.ALL_CACHED
        val uncacheGate = gates.first { it.action == ShelfAction.UNCACHE }
        if (!uncacheGate.enabled) return ActMark.NONE_CACHED
        val readGate = gates.first { it.action == ShelfAction.MARK_READ }
        if (!readGate.enabled) return ActMark.ALL_READ
        return ActMark.PLAIN
    }

    private fun onReset(): ShelfactState {
        state = emptyState()
        lastMark = ActMark.PLAIN
        refreshStage()
        return state
    }

    /** 按非法标记 / 是否空选 / 是否存在禁用闸口落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            invalidSeen -> ActStage.Failed
            state.selectedCount == 0 -> ActStage.Empty
            state.gates.any { !it.enabled } -> ActStage.Degraded
            else -> ActStage.Ready
        }
    }

    companion object {
        /** 禁用原因文案键：空选。 */
        const val REASON_EMPTY_SELECTION: String = "reason.shelfact.empty_selection"

        /** 禁用原因文案键：全部已缓存。 */
        const val REASON_ALL_CACHED: String = "reason.shelfact.all_cached"

        /** 禁用原因文案键：一本未缓存。 */
        const val REASON_NONE_CACHED: String = "reason.shelfact.none_cached"

        /** 禁用原因文案键：全部已读。 */
        const val REASON_ALL_READ: String = "reason.shelfact.all_read"

        private fun emptyState(): ShelfactState = ShelfactState(
            selectedCount = 0,
            books = emptyList(),
            gates = emptyList(),
        )
    }
}
