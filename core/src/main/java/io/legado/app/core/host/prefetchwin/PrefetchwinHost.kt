package io.legado.app.core.host.prefetchwin

/**
 * 预取窗口宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 窗口口径：
 * - 双向各取 [WIN_DEFAULT_PREV] / [WIN_DEFAULT_NEXT] 章；Forward 只取向后，
 *   Backward 只取向前，Both 两边都取；
 * - 候选序固定为 center+1、center-1、center+2、center-2，越界章直接不入列；
 * - 中心章原始值越界先钳位到合法区间，落 Degraded 并留痕 clamped；
 * - 章节总数小于 1 按非法处理，进 Failed 态，不臆造章号；
 * - 解析后无任何候选章（如单章书）落 Empty 态。
 */
class PrefetchwinHost {

    /** 当前窗口只读快照（不可变，外部只读）。 */
    var state: WinState = WinState(-1, 0, WinDirection.Both, 0, 0, emptyList(), false, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WinStage = WinStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WinMark = WinMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PrefetchwinStats = PrefetchwinStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WinEvent): WinState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WinEvent.Resolve -> onResolve(event.center, event.totalChapters, event.direction, event.nowMs)
            WinEvent.Reset -> onReset()
        }
    }

    private fun onResolve(center: Int, totalChapters: Int, direction: WinDirection, nowMs: Long): WinState {
        if (totalChapters < 1) {
            stage = WinStage.Failed
            reason = "章节总数非法：totalChapters=$totalChapters"
            lastMark = WinMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WinState(center, totalChapters, direction, 0, 0, emptyList(), false, reason)
            return state
        }
        val clampedCenter = center.coerceIn(0, totalChapters - 1)
        val clamped = clampedCenter != center
        val prevCount = if (direction == WinDirection.Forward) 0 else WIN_DEFAULT_PREV
        val nextCount = if (direction == WinDirection.Backward) 0 else WIN_DEFAULT_NEXT
        val chapters = buildChapters(clampedCenter, totalChapters, prevCount, nextCount)
        // 两侧计数按实际入列章数回告：越界被丢弃的候选不计入。
        val actualPrev = chapters.count { it < clampedCenter }
        val actualNext = chapters.count { it > clampedCenter }
        val mark: WinMark = if (clamped) WinMark.CLAMPED else WinMark.PLAIN
        reason = if (clamped) "中心章越界已钳位：raw=$center" else ""
        stage = when {
            chapters.isEmpty() -> WinStage.Empty
            clamped -> WinStage.Degraded
            else -> WinStage.Ready
        }
        lastMark = mark
        stats = if (chapters.isEmpty()) {
            stats.copy(resolvedCount = stats.resolvedCount + 1, emptyCount = stats.emptyCount + 1)
        } else {
            stats.copy(resolvedCount = stats.resolvedCount + 1, clampedCount = stats.clampedCount + if (clamped) 1 else 0)
        }
        state = WinState(
            center = clampedCenter,
            totalChapters = totalChapters,
            direction = direction,
            prevCount = actualPrev,
            nextCount = actualNext,
            chapters = chapters,
            clamped = clamped,
            reason = reason,
        )
        return state
    }

    /** 按固定优先级序展开候选章；两侧取章数受 [WIN_MAX_ARM] 硬上限保护。 */
    private fun buildChapters(center: Int, total: Int, prevCount: Int, nextCount: Int): List<Int> {
        val out = mutableListOf<Int>()
        var prevLeft = prevCount
        var nextLeft = nextCount
        var step = 1
        while ((prevLeft > 0 || nextLeft > 0) && step <= WIN_MAX_ARM) {
            val next = center + step
            if (nextLeft > 0 && next < total) {
                out.add(next)
                nextLeft--
            }
            val prev = center - step
            if (prevLeft > 0 && prev >= 0) {
                out.add(prev)
                prevLeft--
            }
            step++
        }
        return out.toList()
    }

    private fun onReset(): WinState {
        stage = WinStage.Empty
        reason = ""
        lastMark = WinMark.PLAIN
        state = WinState(-1, 0, WinDirection.Both, 0, 0, emptyList(), false, "")
        return state
    }
}
