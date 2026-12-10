package io.legado.app.core.a2.prefetch2

/**
 * 预取统计只读快照：窗口运行次数、四类闸标计数、平均窗口章数、缓存命中计数。
 *
 * 为什么用不可变快照：计数在翻页链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态（比如次数已加、章数和还没加）；取快照时刻冻结一帧，平均窗口章数
 * 与各计数基于同一帧数字对账。
 *
 * @param prefetchRuns 窗口计算总次数（含非法配置调用）
 * @param cachedCount 已在缓存内被跳过的候选章条数
 * @param clampedCount 发生过越界钳制的窗口次数
 * @param emptyWindowCount 钳完之后候选为空的窗口次数
 * @param invalidCount 配置或坐标非法的窗口次数
 * @param avgWindowChapters 平均窗口章数；只按合法窗口摊，零合法记录为 0 不除零
 */
data class PrefetchStats(
    val prefetchRuns: Long,
    val cachedCount: Long,
    val clampedCount: Long,
    val emptyWindowCount: Long,
    val invalidCount: Long,
    val avgWindowChapters: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: PrefetchStats = PrefetchStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：窗口回执与优先级回执两条支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：窗口圈范围与优先级排次序在不同时机到达，合在一个
 * 入口会强迫上层先凑齐两类数据再上报；两条支路各自留痕，互不拖慢。
 */
class PrefetchStatsRecorder {

    private var prefetchRuns = 0L
    private var cachedCount = 0L
    private var clampedCount = 0L
    private var emptyWindowCount = 0L
    private var invalidCount = 0L

    /** 合法窗口的章数总账与合法窗口次数，用于摊平均窗口章数。 */
    private var windowChapterSum = 0L
    private var validWindowRuns = 0L

    /** 上报一次窗口计算：累加运行次数与各闸标；非法窗口不进平均章数分母。 */
    fun recordWindow(result: WindowResult) {
        prefetchRuns++
        if (result.invalid) {
            invalidCount++
            return
        }
        if (result.clamped) clampedCount++
        if (result.emptyWindow) emptyWindowCount++
        validWindowRuns++
        windowChapterSum += result.chapters.size.toLong()
    }

    /** 上报一次优先级排序：只累加缓存命中条数，不重复计窗口运行次数。 */
    fun recordPrize(result: PrizeResult) {
        cachedCount += result.cachedCount
    }

    /** 取当前计数只读快照；平均章长按合法窗口摊，零合法记录返 0。 */
    fun snapshot(): PrefetchStats {
        val avg = if (validWindowRuns == 0L) {
            0.0
        } else {
            windowChapterSum.toDouble() / validWindowRuns
        }
        return PrefetchStats(
            prefetchRuns = prefetchRuns,
            cachedCount = cachedCount,
            clampedCount = clampedCount,
            emptyWindowCount = emptyWindowCount,
            invalidCount = invalidCount,
            avgWindowChapters = avg,
        )
    }
}
