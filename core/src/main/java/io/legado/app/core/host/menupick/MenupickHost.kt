package io.legado.app.core.host.menupick

/**
 * 菜单取舍状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 有效选区 = hasSelection 且选区字数 > 0；无选区时字典 / 笔记条件一律不生效；
 * - 固定顺序：复制 → 查字典 → 笔记 → 翻译 → 分享 → 更多；「更多」仅在确有可操作项时尾随；
 * - 负选区长度记非法并夹回 0；声明有选区但字数为 0 视为条件自相矛盾，记降级；
 * - 四态：Ready / Degraded（条件被降级）/ Empty（无可取项）/ Failed（上下文缺失）。
 */
class MenupickHost {

    /** 当前取舍快照（不可变，外部只读）。 */
    var state: PickState = PickState(emptyList(), PickInput(false, false, false, 0), 0)
        private set

    /** 宿主显式状态。 */
    var stage: PickStage = PickStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PickMark = PickMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MenupickStats = MenupickStats.Empty
        private set

    private var currentInput: PickInput = PickInput(false, false, false, 0)

    /**
     * 事件入口。
     * 为什么选区归一、条件取舍与固定序收口在本入口：有效选区判定、字典/笔记条件与更多项尾随只随本入口推进，
     * 外部不就地改项集合，保证同一组条件重复迁移四态结论一致，复位只清取舍结果而累计台账不清零。
     */
    fun dispatch(event: PickEvent): PickState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PickEvent.ContextReady -> onContextReady(event.input)
            is PickEvent.ContextMissing -> onContextMissing(event.reason)
            PickEvent.Reset -> onReset()
        }
    }

    private fun onContextReady(raw: PickInput): PickState {
        val negative = raw.selectionLength < 0
        val clampedLength = if (negative) 0 else raw.selectionLength
        val inconsistent = raw.hasSelection && raw.selectionLength == 0
        val invalid = negative || inconsistent
        val norm = raw.copy(selectionLength = clampedLength)
        currentInput = norm

        val selActive = norm.hasSelection && clampedLength > 0
        val items = mutableListOf<PickItem>()
        if (selActive) {
            items.add(PickItem.Copy)
            if (norm.hasDictionary) items.add(PickItem.Lookup)
            if (norm.hasNote) items.add(PickItem.Note)
            items.add(PickItem.Translate)
            items.add(PickItem.Share)
            if (items.isNotEmpty()) items.add(PickItem.More)
        }
        val actionable = items.count { it != PickItem.More }

        stats = stats.copy(
            invalidCount = stats.invalidCount + if (invalid) 1 else 0,
            clampedCount = stats.clampedCount + if (negative) 1 else 0,
            degradedCount = stats.degradedCount + if (invalid) 1 else 0,
        )

        when {
            invalid -> {
                stage = PickStage.Degraded
                lastMark = PickMark.DEGRADED
                reason = ""
            }
            items.isEmpty() -> {
                stage = PickStage.Empty
                lastMark = PickMark.PLAIN
                reason = ""
            }
            else -> {
                stage = PickStage.Ready
                lastMark = PickMark.PLAIN
                reason = ""
            }
        }
        publish(items, actionable)
        return state
    }

    private fun onContextMissing(reason: String): PickState {
        currentInput = PickInput(false, false, false, 0)
        stage = PickStage.Failed
        this.reason = reason
        lastMark = PickMark.INVALID
        publish(emptyList(), 0)
        return state
    }

    private fun onReset(): PickState {
        if (stage == PickStage.Empty) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = PickMark.INVALID
            return state
        }
        currentInput = PickInput(false, false, false, 0)
        stage = PickStage.Empty
        reason = ""
        lastMark = PickMark.PLAIN
        publish(emptyList(), 0)
        return state
    }

    private fun publish(items: List<PickItem>, actionable: Int) {
        state = PickState(items = items, input = currentInput, actionable = actionable)
    }
}
