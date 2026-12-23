package io.legado.app.core.host.warmblank

/**
 * 预热空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机、无浮点）。
 *
 * 检查口径：
 * - 章节总数为负按损坏输入处理，进 Failed 态；
 * - 总章数为 0 命中 NO_CHAPTERS；
 * - 前后臂长任一为负命中 ILLEGAL_WINDOW；
 * - 待预热队列长度为 0 命中 QUEUE_EMPTY；队列长度为负按口径回退落 Degraded；
 * - 优先级 NO_CHAPTERS > ILLEGAL_WINDOW > QUEUE_EMPTY，先命中先收口。
 */
class WarmblankHost {

    /** 当前空态只读快照（不可变，外部只读）。 */
    var state: WarmblankState = WarmblankState(WarmblankKind.NONE, "", "", 0, 0, 0, 0, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WarmblankStage = WarmblankStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WarmblankMark = WarmblankMark.PLAIN
        private set

    /** 最近一次注入的时间戳；不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WarmblankStats = WarmblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WarmblankEvent): WarmblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WarmblankEvent.Inspect -> onInspect(event.total, event.front, event.back, event.pendingSize, event.nowMs)
            WarmblankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(total: Int, front: Int, back: Int, pendingSize: Int, nowMs: Long): WarmblankState {
        lastNowMs = nowMs
        if (total < 0) {
            stage = WarmblankStage.Failed
            reason = "章节总数损坏：total=$total"
            lastMark = WarmblankMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmblankState(WarmblankKind.NONE, "", "", total, front, back, pendingSize, reason)
            return state
        }
        if (total == 0) {
            stage = WarmblankStage.Empty
            reason = ""
            lastMark = WarmblankMark.NO_CHAPTERS
            stats = stats.copy(noChapterCount = stats.noChapterCount + 1)
            state = WarmblankState(
                kind = WarmblankKind.NO_CHAPTERS,
                copyKey = WARMBLANK_KEY_NO_CHAPTERS,
                suggestion = WARMBLANK_SUGGEST_NO_CHAPTERS,
                total = total,
                front = front,
                back = back,
                pendingSize = pendingSize,
                reason = reason,
            )
            return state
        }
        if (front < 0 || back < 0) {
            stage = WarmblankStage.Empty
            reason = ""
            lastMark = WarmblankMark.ILLEGAL_WINDOW
            stats = stats.copy(illegalWindowCount = stats.illegalWindowCount + 1)
            state = WarmblankState(
                kind = WarmblankKind.ILLEGAL_WINDOW,
                copyKey = WARMBLANK_KEY_ILLEGAL_WINDOW,
                suggestion = WARMBLANK_SUGGEST_ILLEGAL_WINDOW,
                total = total,
                front = front,
                back = back,
                pendingSize = pendingSize,
                reason = reason,
            )
            return state
        }
        if (pendingSize < 0) {
            stage = WarmblankStage.Degraded
            reason = "队列长度损坏：pendingSize=$pendingSize，按队列已空回退"
            lastMark = WarmblankMark.QUEUE_EMPTY
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            state = WarmblankState(
                kind = WarmblankKind.QUEUE_EMPTY,
                copyKey = WARMBLANK_KEY_QUEUE_EMPTY,
                suggestion = WARMBLANK_SUGGEST_QUEUE_EMPTY,
                total = total,
                front = front,
                back = back,
                pendingSize = pendingSize,
                reason = reason,
            )
            return state
        }
        if (pendingSize == 0) {
            stage = WarmblankStage.Empty
            reason = ""
            lastMark = WarmblankMark.QUEUE_EMPTY
            stats = stats.copy(queueEmptyCount = stats.queueEmptyCount + 1)
            state = WarmblankState(
                kind = WarmblankKind.QUEUE_EMPTY,
                copyKey = WARMBLANK_KEY_QUEUE_EMPTY,
                suggestion = WARMBLANK_SUGGEST_QUEUE_EMPTY,
                total = total,
                front = front,
                back = back,
                pendingSize = pendingSize,
                reason = reason,
            )
            return state
        }
        stage = WarmblankStage.Ready
        reason = ""
        lastMark = WarmblankMark.PLAIN
        state = WarmblankState(
            kind = WarmblankKind.NONE,
            copyKey = "",
            suggestion = "",
            total = total,
            front = front,
            back = back,
            pendingSize = pendingSize,
            reason = reason,
        )
        return state
    }

    private fun onReset(): WarmblankState {
        stage = WarmblankStage.Empty
        reason = ""
        lastMark = WarmblankMark.PLAIN
        lastNowMs = 0L
        state = WarmblankState(WarmblankKind.NONE, "", "", 0, 0, 0, 0, "")
        return state
    }
}
