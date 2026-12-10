package io.legado.app.core.host.menublank

/**
 * 菜单空态状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 判定优先级：屏幕过小 > 选区失效 > 无可操作项；命中任一即落对应空态；
 * - 每种空态绑定固定标题键、提示键与建议文案，装配侧按键取文案；
 * - 数值非法（负屏宽高 / 负最小尺寸）落 Failed；四态 Ready / Degraded / Empty / Failed。
 */
class MenublankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(null, "", "", "", blank = false)
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MenublankStats = MenublankStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么空态判定、优先级排序与文案键收口在本入口：屏小/选区失效/无可操作项的优先级与取值只随本入口推进，
     * 外部不就地改快照类别与文案，保证同一组评估重复迁移四态结论一致，复位只清视图而累计台账不清零。
     */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.AssessReady -> onAssessReady(event.assessment)
            is BlankEvent.ContextMissing -> onContextMissing(event.reason)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onAssessReady(a: BlankAssessment): BlankState {
        val invalid = a.screenWidth < 0 || a.screenHeight < 0 || a.minWidth < 0 || a.minHeight < 0
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = BlankStage.Failed
            reason = "invalid assessment metrics"
            lastMark = BlankMark.INVALID
            publish(BlankState(null, "", "", "", blank = false))
            return state
        }

        val unmeasured = a.screenWidth == 0 || a.screenHeight == 0
        val smallScreen = a.screenWidth < a.minWidth || a.screenHeight < a.minHeight
        val kind = when {
            smallScreen -> BlankKind.ScreenTooSmall
            !a.selectionValid -> BlankKind.SelectionInvalid
            !a.hasActionable -> BlankKind.NoActionable
            else -> null
        }
        val copy = copyFor(kind)

        when {
            unmeasured -> {
                stage = BlankStage.Degraded
                lastMark = BlankMark.DEGRADED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
            }
            kind == null -> {
                stage = BlankStage.Ready
                lastMark = BlankMark.PLAIN
            }
            else -> {
                stage = BlankStage.Empty
                lastMark = BlankMark.PLAIN
            }
        }
        reason = ""
        publish(BlankState(kind = kind, titleKey = copy.first, hintKey = copy.second,
            suggestion = copy.third, blank = kind != null))
        return state
    }

    private fun onContextMissing(reason: String): BlankState {
        stage = BlankStage.Failed
        this.reason = reason
        lastMark = BlankMark.INVALID
        publish(BlankState(null, "", "", "", blank = false))
        return state
    }

    private fun onReset(): BlankState {
        val wasEmpty = stage == BlankStage.Empty
        stage = BlankStage.Empty
        reason = ""
        // 空态下的复位按被拒处置，计 rejected 并落 INVALID 标记；常规复位归 PLAIN。
        lastMark = if (wasEmpty) BlankMark.INVALID else BlankMark.PLAIN
        if (wasEmpty) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        }
        publish(BlankState(null, "", "", "", blank = false))
        return state
    }

    private fun publish(state: BlankState) {
        this.state = state
    }

    private fun copyFor(kind: BlankKind?): Triple<String, String, String> = when (kind) {
        BlankKind.NoActionable -> Triple(
            "menu.blank.no_actionable.title",
            "menu.blank.no_actionable.hint",
            "长按文本以唤起菜单",
        )
        BlankKind.SelectionInvalid -> Triple(
            "menu.blank.selection_invalid.title",
            "menu.blank.selection_invalid.hint",
            "重新划选文字",
        )
        BlankKind.ScreenTooSmall -> Triple(
            "menu.blank.screen_too_small.title",
            "menu.blank.screen_too_small.hint",
            "放大字体或切换横屏",
        )
        null -> Triple("", "", "")
    }
}
