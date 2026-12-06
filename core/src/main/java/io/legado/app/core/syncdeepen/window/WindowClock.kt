package io.legado.app.core.syncdeepen.window

/**
 * 同步窗口调度裁决：按上次成功时刻与当前时刻算窗口、上限钳制、时钟回拨兜底。
 * 纯 JVM 纯函数：时间一律 nowMs / lastSuccessMs 入参，不读系统时钟、不产生副作用。
 */
object WindowClock {

    /** 回拨安全窗口取上限宽度的一半；为什么取半幅：回拨后历史区间不可信，半幅既留足同步面，又避免把未来时刻当历史重拉。 */
    private const val SAFE_SPAN_RATIO_NUMERATOR = 2

    /**
     * 是否发生时钟回拨：当前时刻早于上次成功时刻。
     * 为什么单独外露：调度层在构造窗口前可先判回拨，决定是否跳过基于历史区间的增量拉取。
     */
    fun isBacktrack(lastSuccessMs: Long, nowMs: Long): Boolean = nowMs < lastSuccessMs

    /**
     * 裁决本次同步窗口。
     *
     * @param lastSuccessMs 上次同步成功时刻（毫秒）；不得为负。
     * @param nowMs 当前时刻（毫秒）；由调用方入参；不得为负。
     * @param maxSpanMs 窗口宽度上限（毫秒）；必须为正。
     * @return 裁决后的 [SyncWindow]；正常路径起点为上次成功时刻，回拨路径起点为 nowMs。
     * @throws IllegalArgumentException 上限非正或时间戳为负时抛出；不静默兜底成 0。
     */
    fun compute(lastSuccessMs: Long, nowMs: Long, maxSpanMs: Long): SyncWindow {
        require(maxSpanMs > 0) { "maxSpanMs 必须为正，实际 $maxSpanMs" }
        require(lastSuccessMs >= 0 && nowMs >= 0) { "时间戳不得为负" }

        if (isBacktrack(lastSuccessMs, nowMs)) {
            // 回拨兜底：上次成功时刻落在未来，不能作为历史区间起点；向前取半幅安全窗口并留痕。
            val safeSpan = maxSpanMs / SAFE_SPAN_RATIO_NUMERATOR
            val trace = WindowTrace(
                WindowTraceKind.Backtrack,
                "nowMs=$nowMs 早于 lastSuccessMs=$lastSuccessMs，改用安全窗口",
            )
            return SyncWindow(
                startMs = nowMs,
                endMs = nowMs + safeSpan,
                backtracked = true,
                traces = listOf(trace),
            )
        }

        val rawSpan = nowMs - lastSuccessMs
        if (rawSpan > maxSpanMs) {
            // 上限钳制：跨度太大说明上次成功距今过久，只回拉最近一个上限宽度，避免一次性拉爆对端。
            val trace = WindowTrace(
                WindowTraceKind.Clamped,
                "跨度 $rawSpan 超过上限 $maxSpanMs，钳制到上限",
            )
            return SyncWindow(
                startMs = nowMs - maxSpanMs,
                endMs = nowMs,
                backtracked = false,
                traces = listOf(
                    trace,
                    WindowTrace(WindowTraceKind.Normal, "按上次成功时刻起算"),
                ),
            )
        }

        return SyncWindow(
            startMs = lastSuccessMs,
            endMs = nowMs,
            backtracked = false,
            traces = listOf(WindowTrace(WindowTraceKind.Normal, "按上次成功时刻起算")),
        )
    }
}
