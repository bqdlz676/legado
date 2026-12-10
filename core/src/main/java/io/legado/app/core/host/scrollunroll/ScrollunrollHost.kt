package io.legado.app.core.host.scrollunroll

/**
 * 卷轴收展判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [UnrollHostState.Empty]；[UnrollEvent.Evaluate] 按优先级判定；
 * - 总长 / 已展长为负、轴径非正、已展长超过总长归 [UnrollKind.Invalid]，落 [UnrollHostState.Failed]；
 * - 剩余长度为零落 [UnrollHostState.Empty]；露出比例达临近线落 [UnrollHostState.Degraded]；
 * - 文案键与建议为内置固定值，Host 不拼展示文案；非法态除 DataMissing / Reset 外驳回。
 */
class ScrollunrollHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: UnrollHostState = UnrollHostState.Empty(UnrollSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: UnrollMark = UnrollMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollunrollStats = ScrollunrollStats.Empty
        private set

    private var snapshot: UnrollSnapshot = UnrollSnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: UnrollEvent): UnrollHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is UnrollEvent.Evaluate -> onEvaluate(event)
            is UnrollEvent.DataMissing -> onDataMissing(event.reason)
            UnrollEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(event: UnrollEvent.Evaluate): UnrollHostState {
        if (state is UnrollHostState.Failed) {
            mark = UnrollMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = UnrollHostState.Failed(snapshot, "数据缺失态，事件被驳回")
            return state
        }

        val invalid = event.totalLen <= 0L ||
            event.unrolledLen < 0L ||
            event.axleDiameter <= 0 ||
            event.unrolledLen > event.totalLen ||
            event.totalLen > MAX_TOTAL

        val remainingLen = event.totalLen - event.unrolledLen
        val circumference = event.axleDiameter.toLong() * CIRCUMFERENCE_RATIO
        val remainingTurns = if (circumference <= 0L) 0L else remainingLen / circumference
        val exposedPermille = if (event.totalLen <= 0L) {
            0
        } else {
            (event.unrolledLen * PERMILLE_FULL / event.totalLen).toInt()
        }
        val fullyUnrolled = remainingLen == 0L

        val kind = when {
            invalid -> UnrollKind.Invalid
            fullyUnrolled -> UnrollKind.Exhausted
            exposedPermille >= NEAR_END_PERMILLE -> UnrollKind.NearEnd
            else -> UnrollKind.Ready
        }

        snapshot = UnrollSnapshot(
            kind = kind,
            totalLen = event.totalLen,
            unrolledLen = event.unrolledLen,
            axleDiameter = event.axleDiameter,
            remainingLen = remainingLen,
            remainingTurns = remainingTurns,
            exposedPermille = exposedPermille,
            fullyUnrolled = fullyUnrolled,
            copyKey = copyKeyOf(kind),
            suggestions = suggestionsOf(kind),
            reason = reasonOf(kind),
            nowMs = event.nowMs,
        )
        stats = stats.copy(evaluateCount = stats.evaluateCount + 1)

        state = when (kind) {
            UnrollKind.Invalid -> {
                mark = UnrollMark.INVALID
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                UnrollHostState.Failed(snapshot, reasonOf(kind))
            }
            UnrollKind.Exhausted -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                UnrollHostState.Empty(snapshot)
            }
            UnrollKind.NearEnd -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                UnrollHostState.Degraded(snapshot, "临近展尽，剩余余量不多")
            }
            UnrollKind.Ready -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                UnrollHostState.Ready(snapshot)
            }
        }
        return state
    }

    private fun onDataMissing(reason: String): UnrollHostState {
        snapshot = UnrollSnapshot(
            kind = UnrollKind.Invalid,
            totalLen = 0L,
            unrolledLen = 0L,
            axleDiameter = 0,
            remainingLen = 0L,
            remainingTurns = 0L,
            exposedPermille = 0,
            fullyUnrolled = false,
            copyKey = copyKeyOf(UnrollKind.Invalid),
            suggestions = suggestionsOf(UnrollKind.Invalid),
            reason = reason,
            nowMs = 0L,
        )
        mark = UnrollMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = UnrollHostState.Failed(snapshot, reason)
        return state
    }

    private fun onReset(): UnrollHostState {
        snapshot = UnrollSnapshot.Empty
        mark = UnrollMark.OK
        state = UnrollHostState.Empty(snapshot)
        return state
    }

    private fun copyKeyOf(kind: UnrollKind): String = when (kind) {
        UnrollKind.Ready -> ""
        UnrollKind.NearEnd -> "scroll.unroll.near_end"
        UnrollKind.Exhausted -> "scroll.unroll.exhausted"
        UnrollKind.Invalid -> "scroll.unroll.invalid"
    }

    private fun suggestionsOf(kind: UnrollKind): List<String> = when (kind) {
        UnrollKind.Ready -> emptyList()
        UnrollKind.NearEnd -> listOf("放慢翻页节奏", "提前载入下一卷")
        UnrollKind.Exhausted -> listOf("查看卷末批注", "进入下一卷")
        UnrollKind.Invalid -> listOf("检查卷轴长度参数", "重新进入阅读页")
    }

    private fun reasonOf(kind: UnrollKind): String = when (kind) {
        UnrollKind.Invalid -> "卷轴长度或轴径参数非法，无法判定收展边界"
        UnrollKind.Exhausted -> "卷轴已展尽"
        UnrollKind.NearEnd -> "临近展尽"
        UnrollKind.Ready -> ""
    }

    private companion object {
        /** 单圈周长对轴径的整数倍率（周长 ≈ 3 × 轴径）。 */
        const val CIRCUMFERENCE_RATIO: Long = 3L

        /** 露出比例临近线（千分比）：达到即视为临近展尽。 */
        const val NEAR_END_PERMILLE: Int = 900

        /** 千分比满值。 */
        const val PERMILLE_FULL: Long = 1000L

        /** 总长上限：超出视为非法输入。 */
        const val MAX_TOTAL: Long = 100_000_000L
    }
}
