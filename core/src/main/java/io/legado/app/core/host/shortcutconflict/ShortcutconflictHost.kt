package io.legado.app.core.host.shortcutconflict

/**
 * 快捷键冲突检测迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 同一编码下两条及以上绑定即冲突，按登记先后成相邻冲突对；
 * - 建议解绑项取首个冲突组中最后登记的动作；
 * - 负编码 / 空标识 / 负时刻：落非法态，不抛异常；
 * - 移除查无此项：按乱序拒收；
 * - 四态 Ready / Degraded(存在冲突) / Empty(无绑定样本) / Failed(非法入参)。
 *
 * 为什么这样做：同码分组、相邻冲突对与建议解绑项收口在本类，壳层只发登记 / 移除 / 扫描事件，
 * 不就地拼冲突表，避免各入口对同一绑定集合各扫一套；适用条件：不读系统时钟，nowMs 由外部入参透传，不碰平台类型。
 */
class ShortcutconflictHost {

    /** 当前检测快照（不可变，外部只读）。 */
    var state: ConflictState = ConflictState(
        pairs = emptyList(),
        suggestUnbind = "",
        pairCount = 0,
        bindingCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ConflictStage = ConflictStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ConflictMark = ConflictMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShortcutconflictStats = ShortcutconflictStats.Empty
        private set

    /** 动作标识 → 编码；保序，冲突组按登记先后排列。 */
    private val bindings: LinkedHashMap<String, Int> = LinkedHashMap()

    /** 事件入口。 */
    fun dispatch(event: ConflictEvent): ConflictState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ConflictEvent.AddBinding -> onAdd(event.actionId, event.code)
            is ConflictEvent.RemoveBinding -> onRemove(event.actionId)
            is ConflictEvent.Evaluate -> onEvaluate(event.nowMs)
            ConflictEvent.Reset -> onReset()
        }
    }

    /** 直接登记入口；非法入参不覆盖既有绑定表。 */
    fun addBinding(actionId: String, code: Int): ConflictState {
        if (actionId.trim().isEmpty() || code < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ConflictMark.INVALID
            lastHint = "invalid-add"
            stage = ConflictStage.Failed
            reason = "binding input out of range"
            return state
        }
        bindings[actionId.trim()] = code
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = ConflictMark.PLAIN
        lastHint = ""
        rescan()
        return state
    }

    private fun onAdd(actionId: String, code: Int): ConflictState =
        addBinding(actionId, code)

    private fun onRemove(actionId: String): ConflictState {
        if (actionId.trim().isEmpty()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ConflictMark.INVALID
            lastHint = "invalid-remove"
            stage = ConflictStage.Failed
            reason = "remove action id is blank"
            return state
        }
        val target = actionId.trim()
        if (!bindings.containsKey(target)) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ConflictMark.REJECTED
            lastHint = "remove-missing"
            return state
        }
        bindings.remove(target)
        lastMark = ConflictMark.PLAIN
        lastHint = ""
        rescan()
        return state
    }

    private fun onEvaluate(nowMs: Long): ConflictState {
        if (nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ConflictMark.INVALID
            lastHint = "negative-evaluate-time"
            stage = ConflictStage.Failed
            reason = "evaluate time is negative"
            return state
        }
        rescan()
        if (state.pairCount > 0) {
            stats = stats.copy(conflictCount = stats.conflictCount + state.pairCount)
            lastMark = ConflictMark.CONFLICT
            lastHint = "conflict-present"
        } else {
            stats = stats.copy(clearCount = stats.clearCount + 1)
            lastMark = ConflictMark.CLEAR
            lastHint = ""
        }
        return state
    }

    private fun onReset(): ConflictState {
        state = ConflictState(
            pairs = emptyList(),
            suggestUnbind = "",
            pairCount = 0,
            bindingCount = 0,
        )
        bindings.clear()
        stage = ConflictStage.Empty
        reason = ""
        lastMark = ConflictMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按编码分组，相邻登记动作成冲突对；建议解绑项取首个冲突组末位动作。 */
    private fun rescan() {
        val groups: LinkedHashMap<Int, MutableList<String>> = LinkedHashMap()
        for ((actionId, code) in bindings) {
            val bucket = groups[code] ?: mutableListOf()
            bucket.add(actionId)
            groups[code] = bucket
        }
        val pairs: MutableList<ConflictPair> = mutableListOf()
        var suggestion = ""
        for ((code, actions) in groups) {
            if (actions.size >= 2) {
                if (suggestion.isEmpty()) {
                    suggestion = actions.last()
                }
                var index = 0
                while (index + 1 < actions.size) {
                    pairs.add(
                        ConflictPair(
                            code = code,
                            firstAction = actions[index],
                            secondAction = actions[index + 1],
                        ),
                    )
                    index += 1
                }
            }
        }
        state = ConflictState(
            pairs = pairs,
            suggestUnbind = suggestion,
            pairCount = pairs.size,
            bindingCount = bindings.size,
        )
        refreshStage()
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == ConflictStage.Failed) return
        stage = when {
            state.bindingCount == 0 -> ConflictStage.Empty
            state.pairCount > 0 -> ConflictStage.Degraded
            else -> ConflictStage.Ready
        }
    }
}
