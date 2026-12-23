package io.legado.app.core.host.warmwin

/**
 * 预热窗口宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机、无浮点）。
 *
 * 窗口口径：
 * - 向后臂长 back 决定 current+1 … current+back，向前臂长 front 决定 current-1 … current-front；
 * - 候选先按向后升序展开，再按向前降序展开；越界章直接不入列；
 * - 当前章原始值越界先夹紧到合法区间，落 Degraded 并留痕 clamped；
 * - 臂长超过 [WARMWIN_MAX_ARM] 截到上限，落 Degraded 并留痕 clipped；
 * - 章节总数小于 1 或臂长为负按非法处理，进 Failed 态，不臆造章号；
 * - 解析后无任何候选章（如单章书）落 Empty 态。
 */
class WarmwinHost {

    /** 当前窗口只读快照（不可变，外部只读）。 */
    var state: WarmwinState = WarmwinState(-1, 0, 0, 0, emptyList(), 0, false, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WarmwinStage = WarmwinStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WarmwinMark = WarmwinMark.PLAIN
        private set

    /** 最近一次注入的时间戳；不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WarmwinStats = WarmwinStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WarmwinEvent): WarmwinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WarmwinEvent.Resolve -> onResolve(event.current, event.total, event.front, event.back, event.nowMs)
            WarmwinEvent.Reset -> onReset()
        }
    }

    private fun onResolve(current: Int, total: Int, front: Int, back: Int, nowMs: Long): WarmwinState {
        lastNowMs = nowMs
        if (total < WARMWIN_MIN_TOTAL) {
            stage = WarmwinStage.Failed
            reason = "章节总数非法：total=$total"
            lastMark = WarmwinMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmwinState(current, total, front, back, emptyList(), 0, false, reason)
            return state
        }
        if (front < 0 || back < 0) {
            stage = WarmwinStage.Failed
            reason = "窗口大小非法：front=$front back=$back"
            lastMark = WarmwinMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmwinState(current, total, front, back, emptyList(), 0, false, reason)
            return state
        }
        val armFront = front.coerceAtMost(WARMWIN_MAX_ARM)
        val armBack = back.coerceAtMost(WARMWIN_MAX_ARM)
        val clipped = armFront != front || armBack != back
        val clampedCurrent = current.coerceIn(0, total - 1)
        val clamped = clampedCurrent != current
        val raw = mutableListOf<Int>()
        var step = 1
        while (step <= armBack) {
            raw.add(clampedCurrent + step)
            step++
        }
        step = 1
        while (step <= armFront) {
            raw.add(clampedCurrent - step)
            step++
        }
        val unique = mutableListOf<Int>()
        val seen = mutableSetOf<Int>()
        for (candidate in raw) {
            if (candidate < 0 || candidate >= total) continue
            if (seen.add(candidate)) {
                unique.add(candidate)
            }
        }
        val duplicates = raw.size - unique.size
        reason = when {
            clamped -> "当前章越界已夹紧：raw=$current"
            clipped -> "臂长超出上限已截短：front=$front back=$back"
            else -> ""
        }
        stage = when {
            unique.isEmpty() -> WarmwinStage.Empty
            clamped || clipped -> WarmwinStage.Degraded
            else -> WarmwinStage.Ready
        }
        lastMark = when {
            unique.isEmpty() -> WarmwinMark.EMPTY
            clamped -> WarmwinMark.CLAMPED
            clipped -> WarmwinMark.CLIPPED
            else -> WarmwinMark.PLAIN
        }
        stats = when {
            unique.isEmpty() -> stats.copy(
                resolvedCount = stats.resolvedCount + 1,
                emptyCount = stats.emptyCount + 1,
                dedupCount = stats.dedupCount + duplicates,
            )
            else -> stats.copy(
                resolvedCount = stats.resolvedCount + 1,
                clampedCount = stats.clampedCount + if (clamped) 1 else 0,
                clippedCount = stats.clippedCount + if (clipped) 1 else 0,
                dedupCount = stats.dedupCount + duplicates,
            )
        }
        state = WarmwinState(
            current = clampedCurrent,
            total = total,
            front = front,
            back = back,
            chapters = unique.toList(),
            duplicates = duplicates,
            clamped = clamped,
            reason = reason,
        )
        return state
    }

    private fun onReset(): WarmwinState {
        stage = WarmwinStage.Empty
        reason = ""
        lastMark = WarmwinMark.PLAIN
        lastNowMs = 0L
        state = WarmwinState(-1, 0, 0, 0, emptyList(), 0, false, "")
        return state
    }
}
