package io.legado.app.core.a2.weight2

/**
 * weight2 统计画像只读快照：归一轮次、条目数、分模式调用数与三态分桶。
 *
 * 为什么用不可变快照：归一链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param entryCount 累计归一后条目数
 * @param sumCalls 累计和归一调用数
 * @param maxCalls 累计最大归一调用数
 * @param softmaxCalls 累计软最大调用数
 * @param assumedCount 推定态结果数（空序列）
 * @param clampedCount 钳制态结果数（软最大平移收口）
 * @param invalidCount 非法态结果数（负权 / 全零）
 */
data class Weight2Stats2(
    val rounds: Int,
    val entryCount: Int,
    val sumCalls: Int,
    val maxCalls: Int,
    val softmaxCalls: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Weight2Stats2 = Weight2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：归一回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；归一公式与三态收口归 [WeightNorm2]。
 */
class Weight2Stats2Recorder {

    private var rounds = 0
    private var entries = 0
    private var sum = 0
    private var max = 0
    private var softmax = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Weight2Mark2) {
        when (mark) {
            Weight2Mark2.ASSUMED -> assumed++
            Weight2Mark2.CLAMPED -> clamped++
            Weight2Mark2.INVALID -> invalid++
            Weight2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次归一回执。 */
    fun recordResult(result: Weight2Result2) {
        rounds++
        entries += result.entries.size
        when (result.mode) {
            Weight2Mode2.SUM -> sum++
            Weight2Mode2.MAX -> max++
            Weight2Mode2.SOFTMAX -> softmax++
        }
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Weight2Stats2 = Weight2Stats2(
        rounds = rounds,
        entryCount = entries,
        sumCalls = sum,
        maxCalls = max,
        softmaxCalls = softmax,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
