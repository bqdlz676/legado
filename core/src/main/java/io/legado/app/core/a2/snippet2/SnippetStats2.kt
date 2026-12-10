package io.legado.app.core.a2.snippet2

/**
 * 片段切片统计画像（统计画像件）。
 *
 * 单次回执是即时结论，画像是跨轮累计回显；累计放 [Recorder]，快照拷出后外部拿不到
 * 可变状态。纯数据、不可变。
 */
data class SnippetStats2(
    val rounds: Int,
    val hitCount: Int,
    val windowCount: Int,
    val clippedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val avgWindowLen: Double,
) {

    companion object {

        /** 空基线：各桶归零、均长 0。 */
        val Empty: SnippetStats2 = SnippetStats2(0, 0, 0, 0, 0, 0, 0, 0.0)

        /**
         * 由累加器装快照；无窗口时均长交归零口径，堵住除零。
         *
         * @param windowLenSum 窗口长度累计和；均长 = 长度和 / 窗口数。
         */
        fun snapshot(
            rounds: Int,
            hitCount: Int,
            windowCount: Int,
            clippedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            windowLenSum: Int,
        ): SnippetStats2 {
            val avgWindowLen = if (windowCount > 0) windowLenSum.toDouble() / windowCount else 0.0
            return SnippetStats2(
                rounds = rounds,
                hitCount = hitCount,
                windowCount = windowCount,
                clippedCount = clippedCount,
                assumedCount = assumedCount,
                clampedCount = clampedCount,
                invalidCount = invalidCount,
                avgWindowLen = avgWindowLen,
            )
        }
    }
}

/**
 * 切片累计记录器：逐轮吃切片回执，就地递增后取快照冻结一帧。实例独立累计，避免串账。
 */
class SnippetStats2Recorder {

    private var rounds = 0
    private var hitCount = 0
    private var windowCount = 0
    private var clippedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var windowLenSum = 0

    /** 记一轮切片回执：分桶累计三态标记与窗口长度。 */
    fun record(result: SnippetResult) {
        rounds += 1
        windowCount += result.windows.size
        result.windows.forEach { window ->
            hitCount += window.ranges.size
            windowLenSum += window.end - window.start
            clippedCount += window.ranges.count { it.mark == Mark2.CLAMPED }
            assumedCount += window.ranges.count { it.mark == Mark2.ASSUMED }
            clampedCount += window.ranges.count { it.mark == Mark2.CLAMPED }
        }
        if (result.invalid) invalidCount += 1
    }

    /** 复制当前计数为只读快照；无记录时交归零口径。 */
    fun snapshot(): SnippetStats2 {
        if (rounds == 0) return SnippetStats2.Empty
        return SnippetStats2.snapshot(
            rounds = rounds,
            hitCount = hitCount,
            windowCount = windowCount,
            clippedCount = clippedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            windowLenSum = windowLenSum,
        )
    }
}
