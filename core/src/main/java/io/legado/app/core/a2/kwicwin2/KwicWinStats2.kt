package io.legado.app.core.a2.kwicwin2

/**
 * 词级上下文窗画像只读快照。
 *
 * 为什么用不可变快照：命中列表在检索链路持续切窗，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param windowCount 窗口区间计算次数
 * @param mergedCount 叠加并后保留的段数
 * @param tokenCount 入账窗口覆盖的词元总数
 * @param assumedCount 推定态条数（词缝最近邻回退）
 * @param clampedCount 钳制态条数（边界截断 / 负取词数）
 * @param invalidCount 非法态条数（空文本 / 区间反转等）
 */
data class KwicWinStats2(
    val rounds: Int,
    val windowCount: Int,
    val mergedCount: Int,
    val tokenCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: KwicWinStats2 = KwicWinStats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            windowCount: Int,
            mergedCount: Int,
            tokenCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): KwicWinStats2 = KwicWinStats2(
            rounds = rounds,
            windowCount = windowCount,
            mergedCount = mergedCount,
            tokenCount = tokenCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：窗口回执就地上报，取 [snapshot] 冻结一帧。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class KwicWinStats2Recorder {

    private var rounds = 0
    private var window = 0
    private var merged = 0
    private var tokens = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: MarkW2) {
        when (mark) {
            MarkW2.ASSUMED -> assumed++
            MarkW2.CLAMPED -> clamped++
            MarkW2.INVALID -> invalid++
            MarkW2.PLAIN -> Unit
        }
    }

    /** 上报一次窗口计算回执。 */
    fun recordWindow(w: WinWindow2) {
        rounds++; window++; tokens += w.tokenCount; bump(w.mark)
    }

    /** 上报一次叠加并结果；按合并后保留段数入账。 */
    fun recordMerge(mergedList: List<WinWindow2>) {
        rounds++; merged += mergedList.size
        mergedList.forEach { bump(it.mark) }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): KwicWinStats2 = KwicWinStats2.snapshot(
        rounds = rounds,
        windowCount = window,
        mergedCount = merged,
        tokenCount = tokens,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
