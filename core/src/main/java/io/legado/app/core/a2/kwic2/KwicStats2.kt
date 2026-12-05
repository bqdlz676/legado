package io.legado.app.core.a2.kwic2

/**
 * 上下文窗口画像只读快照：窗口 / 片段 / 合并计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：命中列表在检索链路持续切窗，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param windowCount 窗口区间计算次数
 * @param hitCount 片段回执次数
 * @param mergeCount 叠加并后保留的段数
 * @param assumedCount 推定态条数（预留档位）
 * @param clampedCount 钳制态条数（边界截断 / 负字数）
 * @param invalidCount 非法态条数（空文本 / 区间反转等）
 */
data class KwicStats2(
    val rounds: Int,
    val windowCount: Int,
    val hitCount: Int,
    val mergeCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: KwicStats2 = KwicStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：窗口回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；切窗 / 拼接 / 合并归 [Kwic2]。
 */
class KwicStats2Recorder {

    private var rounds = 0
    private var window = 0
    private var hit = 0
    private var merged = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Mark2) {
        when (mark) {
            Mark2.ASSUMED -> assumed++
            Mark2.CLAMPED -> clamped++
            Mark2.INVALID -> invalid++
            Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次窗口区间计算。 */
    fun recordWindow(w: KwicWindow2) {
        rounds++; window++; bump(w.mark)
    }

    /** 上报一次片段回执。 */
    fun recordHit(h: KwicHit2) {
        rounds++; hit++; bump(h.mark)
    }

    /** 上报一次叠加并结果；按合并后保留段数入账。 */
    fun recordMerge(merged: List<KwicWindow2>) {
        rounds++; this.merged += merged.size
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): KwicStats2 =
        KwicStats2(
            rounds = rounds,
            windowCount = window,
            hitCount = hit,
            mergeCount = merged,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
