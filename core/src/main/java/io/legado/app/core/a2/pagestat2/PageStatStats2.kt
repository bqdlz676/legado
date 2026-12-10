package io.legado.app.core.a2.pagestat2

/**
 * 分页统计画像只读快照：容量 / 落版轮次 + 溢出分档计数 + 三态分桶计数。
 *
 * @param rounds 入账轮次（容量与落版各记一轮）
 * @param capacityCount 容量计算次数
 * @param fitCount 落版决策次数
 * @param overflowOneCount 单行溢出决策次数
 * @param overflowManyCount 多行溢出决策次数
 * @param assumedCount 推定态回执数
 * @param clampedCount 钳制态回执数
 * @param invalidCount 非法态回执数
 */
data class PageStatStats2(
    val rounds: Int,
    val capacityCount: Int,
    val fitCount: Int,
    val overflowOneCount: Int,
    val overflowManyCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: PageStatStats2 = PageStatStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：容量回执与落版回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；几何归算与策略选择归 [PageCapacityCalc2]。
 */
class PageStatStats2Recorder {

    private var rounds = 0
    private var capacityCount = 0
    private var fit = 0
    private var one = 0
    private var many = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次容量计算回执。 */
    fun recordCapacity(capacity: PageCapacity2) {
        rounds += 1
        capacityCount += 1
        bucket(capacity.mark)
    }

    /** 上报一次落版决策回执；溢出按一行 / 多行分档。 */
    fun recordFit(decision: FitDecision2) {
        rounds += 1
        fit += 1
        when {
            decision.overflowLines == 1 -> one += 1
            decision.overflowLines > 1 -> many += 1
        }
        bucket(decision.mark)
    }

    private fun bucket(mark: PageMark2) {
        when (mark) {
            PageMark2.PLAIN -> Unit
            PageMark2.ASSUMED -> assumed += 1
            PageMark2.CLAMPED -> clamped += 1
            PageMark2.INVALID -> invalid += 1
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): PageStatStats2 = PageStatStats2(
        rounds = rounds,
        capacityCount = capacityCount,
        fitCount = fit,
        overflowOneCount = one,
        overflowManyCount = many,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
