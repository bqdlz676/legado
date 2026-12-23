package io.legado.app.core.host.scrollsway

/**
 * 卷轴摆动判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [SwayHostState.Empty]；[SwayEvent.Evaluate] 按优先级判定；
 * - 速度 / 阻尼越出 0–1000 归 [SwayKind.Invalid]，落 [SwayHostState.Failed]；
 * - 当前速度为零落 [SwayHostState.Empty]；越过阈速落 [SwayHostState.Degraded]；
 * - 回弹帧数按超阈距离折算；非法态除 DataMissing / Reset 外驳回。
 */
class ScrollswayHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SwayHostState = SwayHostState.Empty(SwaySnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: SwayMark = SwayMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ScrollswayStats = ScrollswayStats.Empty
        private set

    private var snapshot: SwaySnapshot = SwaySnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SwayEvent): SwayHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SwayEvent.Evaluate -> onEvaluate(event)
            is SwayEvent.DataMissing -> onDataMissing(event.reason)
            SwayEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(event: SwayEvent.Evaluate): SwayHostState {
        if (state is SwayHostState.Failed) {
            mark = SwayMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = SwayHostState.Failed(snapshot, "数据缺失态，事件被驳回")
            return state
        }

        val invalid = event.speed < 0 || event.speed > FULL ||
            event.damping < 0 || event.damping > FULL

        val retained = FULL - event.damping
        val currentSpeed = if (FULL <= 0) {
            0
        } else {
            (event.speed.toLong() * retained / FULL).toInt()
        }
        val overshoot = currentSpeed > OVERSHOOT_THRESHOLD
        val reboundFrames = if (overshoot) {
            (currentSpeed - OVERSHOOT_THRESHOLD + FRAME_STEP - 1) / FRAME_STEP
        } else {
            0
        }

        val kind = when {
            invalid -> SwayKind.Invalid
            currentSpeed == 0 -> SwayKind.Still
            overshoot -> SwayKind.Overshoot
            else -> SwayKind.Ready
        }

        snapshot = SwaySnapshot(
            kind = kind,
            speed = event.speed,
            damping = event.damping,
            retained = retained,
            currentSpeed = currentSpeed,
            overshoot = overshoot,
            reboundFrames = reboundFrames,
            copyKey = copyKeyOf(kind),
            suggestions = suggestionsOf(kind),
            reason = reasonOf(kind),
            nowMs = event.nowMs,
        )
        stats = stats.copy(evaluateCount = stats.evaluateCount + 1)

        state = when (kind) {
            SwayKind.Invalid -> {
                mark = SwayMark.INVALID
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                SwayHostState.Failed(snapshot, reasonOf(kind))
            }
            SwayKind.Still -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                SwayHostState.Empty(snapshot)
            }
            SwayKind.Overshoot -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                SwayHostState.Degraded(snapshot, "速度越过阈速，回弹校正中")
            }
            SwayKind.Ready -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                SwayHostState.Ready(snapshot)
            }
        }
        return state
    }

    private fun onDataMissing(reason: String): SwayHostState {
        snapshot = SwaySnapshot(
            kind = SwayKind.Invalid,
            speed = 0,
            damping = 0,
            retained = 0,
            currentSpeed = 0,
            overshoot = false,
            reboundFrames = 0,
            copyKey = copyKeyOf(SwayKind.Invalid),
            suggestions = suggestionsOf(SwayKind.Invalid),
            reason = reason,
            nowMs = 0L,
        )
        mark = SwayMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = SwayHostState.Failed(snapshot, reason)
        return state
    }

    private fun onReset(): SwayHostState {
        snapshot = SwaySnapshot.Empty
        mark = SwayMark.OK
        state = SwayHostState.Empty(snapshot)
        return state
    }

    private fun copyKeyOf(kind: SwayKind): String = when (kind) {
        SwayKind.Ready -> ""
        SwayKind.Overshoot -> "scroll.sway.overshoot"
        SwayKind.Still -> "scroll.sway.still"
        SwayKind.Invalid -> "scroll.sway.invalid"
    }

    private fun suggestionsOf(kind: SwayKind): List<String> = when (kind) {
        SwayKind.Ready -> emptyList()
        SwayKind.Overshoot -> listOf("放慢翻页惯性", "提高回弹阻尼")
        SwayKind.Still -> listOf("轻触起滑", "快速滑动翻页")
        SwayKind.Invalid -> listOf("检查摆动速度参数", "重新进入阅读页")
    }

    private fun reasonOf(kind: SwayKind): String = when (kind) {
        SwayKind.Invalid -> "速度或阻尼越出 0–1000 量程"
        SwayKind.Still -> "惯性速度为零"
        SwayKind.Overshoot -> "速度越过阈速"
        SwayKind.Ready -> ""
    }

    private companion object {
        /** 量程满值：速度与阻尼的上界。 */
        const val FULL: Int = 1000

        /** 过冲阈速：当前速度超过此值判定为过冲。 */
        const val OVERSHOOT_THRESHOLD: Int = 800

        /** 回弹帧步长：每步长一档速度对应一帧回弹。 */
        const val FRAME_STEP: Int = 40
    }
}
