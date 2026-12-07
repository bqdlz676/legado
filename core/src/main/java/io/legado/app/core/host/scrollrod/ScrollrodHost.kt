package io.legado.app.core.host.scrollrod

/**
 * 卷轴撑棒判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [RodHostState.Empty]；[RodEvent.Evaluate] 按优先级判定；
 * - 幅宽 / 棒长 / 露头为负归 [RodKind.Invalid]，落 [RodHostState.Failed]；
 * - 余量为负落 [RodHostState.Empty]（需换棒）；余量低于安全线落 [RodHostState.Degraded]；
 * - 建议露头由棒幅余量折半约束，露头不得超过两端可让余量；非法态除 DataMissing / Reset 外驳回。
 */
class ScrollrodHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: RodHostState = RodHostState.Empty(RodSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: RodMark = RodMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollrodStats = ScrollrodStats.Empty
        private set

    private var snapshot: RodSnapshot = RodSnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RodEvent): RodHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RodEvent.Evaluate -> onEvaluate(event)
            is RodEvent.DataMissing -> onDataMissing(event.reason)
            RodEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(event: RodEvent.Evaluate): RodHostState {
        if (state is RodHostState.Failed) {
            mark = RodMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = RodHostState.Failed(snapshot, "数据缺失态，事件被驳回")
            return state
        }

        val invalid = event.width < 0 ||
            event.rodLen < 0 ||
            event.exposedEnd < 0 ||
            event.width > MAX_WIDTH ||
            event.rodLen > MAX_ROD

        val remainder = event.rodLen - event.width - 2 * event.exposedEnd
        val needReplace = remainder < 0
        val freeHalf = if (event.rodLen > event.width) (event.rodLen - event.width) / 2 else 0
        val suggestedExposed = when {
            freeHalf <= 0 -> 0
            event.exposedEnd > freeHalf -> freeHalf
            else -> event.exposedEnd
        }

        val kind = when {
            invalid -> RodKind.Invalid
            remainder < 0 -> RodKind.Short
            remainder < SAFE_RESERVE -> RodKind.Tight
            else -> RodKind.Ready
        }

        snapshot = RodSnapshot(
            kind = kind,
            width = event.width,
            rodLen = event.rodLen,
            exposedEnd = event.exposedEnd,
            remainder = remainder,
            needReplace = needReplace,
            suggestedExposed = suggestedExposed,
            copyKey = copyKeyOf(kind),
            suggestions = suggestionsOf(kind),
            reason = reasonOf(kind),
            nowMs = event.nowMs,
        )
        stats = stats.copy(evaluateCount = stats.evaluateCount + 1)

        state = when (kind) {
            RodKind.Invalid -> {
                mark = RodMark.INVALID
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                RodHostState.Failed(snapshot, reasonOf(kind))
            }
            RodKind.Short -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                RodHostState.Empty(snapshot)
            }
            RodKind.Tight -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                RodHostState.Degraded(snapshot, "撑棒余量偏紧，预备更换")
            }
            RodKind.Ready -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                RodHostState.Ready(snapshot)
            }
        }
        return state
    }

    private fun onDataMissing(reason: String): RodHostState {
        snapshot = RodSnapshot(
            kind = RodKind.Invalid,
            width = 0,
            rodLen = 0,
            exposedEnd = 0,
            remainder = 0,
            needReplace = false,
            suggestedExposed = 0,
            copyKey = copyKeyOf(RodKind.Invalid),
            suggestions = suggestionsOf(RodKind.Invalid),
            reason = reason,
            nowMs = 0L,
        )
        mark = RodMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = RodHostState.Failed(snapshot, reason)
        return state
    }

    private fun onReset(): RodHostState {
        snapshot = RodSnapshot.Empty
        mark = RodMark.OK
        state = RodHostState.Empty(snapshot)
        return state
    }

    private fun copyKeyOf(kind: RodKind): String = when (kind) {
        RodKind.Ready -> ""
        RodKind.Tight -> "scroll.rod.tight"
        RodKind.Short -> "scroll.rod.short"
        RodKind.Invalid -> "scroll.rod.invalid"
    }

    private fun suggestionsOf(kind: RodKind): List<String> = when (kind) {
        RodKind.Ready -> emptyList()
        RodKind.Tight -> listOf("调小单端露头", "备好更长撑棒")
        RodKind.Short -> listOf("更换加长撑棒", "减小幅宽版式")
        RodKind.Invalid -> listOf("检查撑棒长度参数", "重新进入阅读页")
    }

    private fun reasonOf(kind: RodKind): String = when (kind) {
        RodKind.Invalid -> "撑棒尺寸参数非法，无法计算余量"
        RodKind.Short -> "撑棒短于幅宽，需要更换"
        RodKind.Tight -> "撑棒余量偏紧"
        RodKind.Ready -> ""
    }

    private companion object {
        /** 余量安全线：低于此值视为偏紧。 */
        const val SAFE_RESERVE: Int = 20

        /** 幅宽上限：超出视为非法输入。 */
        const val MAX_WIDTH: Int = 100_000

        /** 棒长上限：超出视为非法输入。 */
        const val MAX_ROD: Int = 200_000
    }
}
