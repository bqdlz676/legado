package io.legado.app.core.host.shortcutblank

/**
 * 快捷键空态判定迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 自定义绑定数为 0：无自定义空态，给文案键与恢复默认建议；
 * - 冲突数 ≥ 自定义数且非零：全部冲突空态，给文案键与解冲突 / 复位建议；
 * - 其余：非空态，文案键与建议键留空；
 * - 负计数 / 负时刻：落非法态，不抛异常；
 * - 四态 Ready / Degraded(全部冲突) / Empty(无自定义) / Failed(非法入参)。
 *
 * 为什么这样做：空态分类、文案键与建议键收口在本类，壳层只发评估事件不就地判空态，
 * 避免各入口对同一绑定集合各判一套；适用条件：不读系统时钟，nowMs 由外部入参透传，不碰平台类型。
 */
class ShortcutblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(
        kind = BlankKind.NONE,
        copyKey = "",
        suggestion = "",
        customCount = 0,
        conflictedCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShortcutblankStats = ShortcutblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Evaluate -> onEvaluate(event.customCount, event.conflictedCount, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
    }

    /** 直接评估入口；非法入参不覆盖既有快照。 */
    fun evaluate(customCount: Int, conflictedCount: Int, nowMs: Long): BlankState {
        if (customCount < 0 || conflictedCount < 0 || nowMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "invalid-evaluate"
            stage = BlankStage.Failed
            reason = "blank input out of range"
            return state
        }
        val kind: BlankKind
        val copyKey: String
        val suggestion: String
        when {
            customCount == 0 -> {
                kind = BlankKind.NO_CUSTOM
                copyKey = "shortcut.blank.noCustom"
                suggestion = "action.restoreDefaults"
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                lastMark = BlankMark.EMPTY
                lastHint = "blank-no-custom"
            }
            conflictedCount >= customCount -> {
                kind = BlankKind.ALL_CONFLICT
                copyKey = "shortcut.blank.allConflict"
                suggestion = "action.resolveConflictOrReset"
                stats = stats.copy(conflictCount = stats.conflictCount + 1)
                lastMark = BlankMark.CONFLICT
                lastHint = "blank-all-conflict"
            }
            else -> {
                kind = BlankKind.NONE
                copyKey = ""
                suggestion = ""
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = BlankMark.PLAIN
                lastHint = ""
            }
        }
        state = BlankState(
            kind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            customCount = customCount,
            conflictedCount = conflictedCount,
        )
        refreshStage()
        return state
    }

    private fun onEvaluate(customCount: Int, conflictedCount: Int, nowMs: Long): BlankState =
        evaluate(customCount, conflictedCount, nowMs)

    private fun onReset(): BlankState {
        state = BlankState(
            kind = BlankKind.NONE,
            copyKey = "",
            suggestion = "",
            customCount = 0,
            conflictedCount = 0,
        )
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == BlankStage.Failed) return
        stage = when (state.kind) {
            BlankKind.NO_CUSTOM -> BlankStage.Empty
            BlankKind.ALL_CONFLICT -> BlankStage.Degraded
            BlankKind.NONE -> BlankStage.Ready
        }
    }
}
