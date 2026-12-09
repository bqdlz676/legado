package io.legado.app.core.host.readtimer

/**
 * 阅读计时判定器（纯 JVM，可单测）。
 * 判定口径：负时长最先拦截；其次超上限截断；再判后台离开阈值；仍有暂停则归暂停；其余为阅读中。
 * 为什么固定这个短路顺序：非法值无可比性必须最先挡；上限是硬约束优先于状态提示；后台离开比主动暂停更需要续读出口。
 */
class ReadTimerHost {

    /**
     * 判定一次会话的计时结果。
     * 适用条件：三段时长任意取值；nowMs 仅入参透传，本方法不取系统时钟；结果恒非空、不抛异常。
     */
    fun evaluate(activeMs: Long, pauseMs: Long, backgroundMs: Long, nowMs: Long): TimerResult {
        if (activeMs < 0 || pauseMs < 0 || backgroundMs < 0) {
            // 负时长：时长方向记录反向，净时长无法成算，按非法兜底。
            return TimerResult.Invalid("存在负时长记录（前台 $activeMs / 暂停 $pauseMs / 后台 $backgroundMs），计时无法成算")
        }
        if (activeMs > ReadTimerBounds.MAX_SESSION_MS) {
            // 超上限：单会话净阅读过长，按上限截断，避免累计值溢出。
            return TimerResult.OverLimit(
                cappedMs = ReadTimerBounds.MAX_SESSION_MS,
                reason = "净阅读 ${activeMs}ms 超单会话上限，按 ${ReadTimerBounds.MAX_SESSION_MS}ms 截断"
            )
        }
        if (backgroundMs > ReadTimerBounds.BACKGROUND_THRESHOLD_MS) {
            // 切后台：离开超过阈值，出口为回到前台续读。
            return TimerResult.Backgrounded(
                netMs = activeMs,
                reason = "后台离开 ${backgroundMs}ms 超阈值，回到前台后继续计时"
            )
        }
        if (pauseMs > 0) {
            // 暂停：主动挂起，暂停时长不计入净阅读。
            return TimerResult.Paused(
                netMs = activeMs,
                reason = "阅读暂停 ${pauseMs}ms，恢复后继续计时"
            )
        }
        // 正常阅读中：原值透传，不标记修复。
        return TimerResult.Running(netMs = activeMs, reason = "阅读进行中，净时长在合法区间内")
    }

    /**
     * 汇总一批计时区间：三段分别累加，负区间在合计时归零，不把负值放大进总账。
     * 适用条件：空列表返回零时长的阅读中结果；nowMs 透传不入算。
     */
    fun accumulate(intervals: List<TimerInterval>, nowMs: Long): TimerResult {
        var active = 0L
        var pause = 0L
        var background = 0L
        intervals.forEach { interval ->
            active += interval.activeMs.coerceAtLeast(0L)
            pause += interval.pauseMs.coerceAtLeast(0L)
            background += interval.backgroundMs.coerceAtLeast(0L)
        }
        return evaluate(active, pause, background, nowMs)
    }

    /**
     * 提取结果净时长：OverLimit 取截断值，Invalid 取 0；其余取净时长。
     * 为什么统一出口：批次统计只需要时长口径，不必逐个 when 分支。
     */
    fun netMsOf(result: TimerResult): Long = when (result) {
        is TimerResult.Running -> result.netMs
        is TimerResult.Paused -> result.netMs
        is TimerResult.Backgrounded -> result.netMs
        is TimerResult.OverLimit -> result.cappedMs
        is TimerResult.Invalid -> 0L
    }

    /** 是否为需回看的边界态：除 Running 外均算边界，供统计边界占比。 */
    fun isBoundary(result: TimerResult): Boolean = result !is TimerResult.Running
}
