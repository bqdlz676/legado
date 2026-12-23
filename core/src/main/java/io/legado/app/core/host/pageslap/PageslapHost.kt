package io.legado.app.core.host.pageslap

/**
 * 连翻拍击合并宿主（纯 JVM，可单测；不读系统钟，时刻由 nowMs 入参）。
 *
 * 口径：次数 ≥2 且间隔 ≤250ms 并入同一次翻页；合并目标页 = 当前页 + 次数；
 * 节流剩余 = max(0, 400 - 距上一拍毫秒)。目标页用 Long 中间量防溢出。
 */
class PageslapHost {

    /** 最近一次拍击结果（不可变，外部只读）。 */
    var lastResult: SlapResult = SlapResult.Empty(reasonKey = "slap.initial")
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PageslapStats = PageslapStats.Empty
        private set

    /**
     * 拍击入口。
     *
     * @param currentPage 当前页序号（非负）。
     * @param consecutiveCount 本次连翻次数；0 落 Empty，负值落 Failed，超 100 夹紧。
     * @param intervalMs 与上一拍间隔毫秒；负值落 Failed。
     * @param lastEventMs 上一拍时刻毫秒入参；晚于 nowMs 落 Failed。
     * @param nowMs 调用时刻毫秒入参，宿主不读取系统时钟。
     */
    fun slap(
        currentPage: Int,
        consecutiveCount: Int,
        intervalMs: Long,
        lastEventMs: Long,
        nowMs: Long,
    ): SlapResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = nowMs)
        val result = when {
            currentPage < 0 -> onFailed(code = 1, reasonKey = "slap.page.negative")
            intervalMs < 0L -> onFailed(code = 2, reasonKey = "slap.interval.negative")
            nowMs < lastEventMs -> onFailed(code = 3, reasonKey = "slap.clock.backward")
            consecutiveCount < 0 -> onFailed(code = 4, reasonKey = "slap.count.negative")
            consecutiveCount == 0 -> onEmpty()
            consecutiveCount > SLAP_COUNT_MAX -> onDegraded(currentPage, consecutiveCount, intervalMs, lastEventMs, nowMs)
            else -> onReady(currentPage, consecutiveCount, intervalMs, lastEventMs, nowMs)
        }
        lastResult = result
        return result
    }

    private fun onReady(
        currentPage: Int,
        count: Int,
        intervalMs: Long,
        lastEventMs: Long,
        nowMs: Long,
    ): SlapResult {
        val merged = count >= SLAP_MERGE_MIN_COUNT && intervalMs <= SLAP_MERGE_INTERVAL_MAX_MS
        val target = targetPage(currentPage, count, merged)
        val remain = throttleRemain(lastEventMs, nowMs)
        accumulate(merged, remain, intervalMs)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return SlapResult.Ready(
            currentPage = currentPage,
            consecutiveCount = count,
            merged = merged,
            mergedTarget = target,
            throttleRemainMs = remain,
        )
    }

    private fun onDegraded(
        currentPage: Int,
        rawCount: Int,
        intervalMs: Long,
        lastEventMs: Long,
        nowMs: Long,
    ): SlapResult {
        val count = rawCount.coerceAtMost(SLAP_COUNT_MAX)
        val clampedBy = rawCount - SLAP_COUNT_MAX
        val merged = count >= SLAP_MERGE_MIN_COUNT && intervalMs <= SLAP_MERGE_INTERVAL_MAX_MS
        val target = targetPage(currentPage, count, merged)
        val remain = throttleRemain(lastEventMs, nowMs)
        accumulate(merged, remain, intervalMs)
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
        return SlapResult.Degraded(
            rawCount = rawCount,
            consecutiveCount = count,
            merged = merged,
            mergedTarget = target,
            throttleRemainMs = remain,
            clampedBy = clampedBy,
        )
    }

    private fun onEmpty(): SlapResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        return SlapResult.Empty(reasonKey = "slap.count.none")
    }

    private fun onFailed(code: Int, reasonKey: String): SlapResult {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        return SlapResult.Failed(code = code, reasonKey = reasonKey)
    }

    private fun accumulate(merged: Boolean, remain: Long, intervalMs: Long) {
        stats = stats.copy(
            mergedCount = stats.mergedCount + if (merged) 1 else 0,
            throttledCount = stats.throttledCount + if (remain > 0L) 1 else 0,
            sumIntervalMs = stats.sumIntervalMs + intervalMs,
        )
    }

    /** 合并翻到当前页 + 次数；未合并单拍到下一页。Long 中间量防溢出。 */
    private fun targetPage(currentPage: Int, count: Int, merged: Boolean): Int {
        val step = if (merged) count else 1
        return (currentPage.toLong() + step.toLong()).toInt()
    }

    /** 节流剩余毫秒：时刻顺序已在上游保证非负。 */
    private fun throttleRemain(lastEventMs: Long, nowMs: Long): Long {
        val elapsed = nowMs - lastEventMs
        val remain = SLAP_THROTTLE_WINDOW_MS - elapsed
        return if (remain > 0L) remain else 0L
    }
}
