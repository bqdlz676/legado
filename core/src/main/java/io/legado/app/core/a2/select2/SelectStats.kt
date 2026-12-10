package io.legado.app.core.a2.select2

/**
 * 选择画像只读快照：选择次数、三类异常标记计数、平均选区长度。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param selectCount 选择上报总次数（区间选择与词扩展合计）
 * @param clampedCount 端点越界被钳回的次数
 * @param swappedCount 起点大于终点、交换为正序的次数
 * @param emptyInputCount 空文本返空区间的次数
 * @param avgLength 平均选区长度；无记录时为 0，不除零
 */
data class SelectStats(
    val selectCount: Long,
    val clampedCount: Long,
    val swappedCount: Long,
    val emptyInputCount: Long,
    val avgLength: Double,
) {
    companion object {
        /** 空基线：五项归零，避免下游对 null 快照拆字段。 */
        val Empty: SelectStats = SelectStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：区间支路与词扩展支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：clamped/swapped 来自手势区间归一化，emptyInput 来自
 * 空文本词扩展，两路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。
 */
class SelectStatsRecorder {

    private var selectCount = 0L
    private var clampedCount = 0L
    private var swappedCount = 0L
    private var emptyInputCount = 0L
    private var lengthSum = 0L

    /** 上报一次区间选择：计次数、钳位/交换标记与选区长度。 */
    fun record(range: RangeResult) {
        selectCount++
        if (range.clamped) clampedCount++
        if (range.swapped) swappedCount++
        lengthSum += range.length.toLong()
    }

    /** 上报一次词扩展：计次数、空输入标记与词长。 */
    fun record(word: WordRange) {
        selectCount++
        if (word.emptyInput) emptyInputCount++
        lengthSum += word.length.toLong()
    }

    /** 取当前计数只读快照；平均长度按选择次数摊，零记录返 0。 */
    fun snapshot(): SelectStats {
        val avg = if (selectCount == 0L) 0.0 else lengthSum.toDouble() / selectCount
        return SelectStats(
            selectCount = selectCount,
            clampedCount = clampedCount,
            swappedCount = swappedCount,
            emptyInputCount = emptyInputCount,
            avgLength = avg,
        )
    }
}
