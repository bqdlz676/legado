package io.legado.app.core.a2.agg2

/**
 * agg2 统计画像只读快照：聚合轮次、选票数、条目数、截断数、并列组数与三态分桶。
 *
 * 为什么用不可变快照：聚合链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param ballotCount 累计入账选票张数
 * @param itemCount 累计聚合条目数
 * @param truncatedCount 累计被截除条目数
 * @param tieGroupCount 累计并列组数
 * @param assumedCount 推定态结果数（存在并列）
 * @param clampedCount 钳制态结果数（尾部截断）
 * @param invalidCount 非法态结果数（空票 / 长度不符 / 负权 / topK 非正）
 */
data class Agg2Stats2(
    val rounds: Int,
    val ballotCount: Int,
    val itemCount: Int,
    val truncatedCount: Int,
    val tieGroupCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Agg2Stats2 = Agg2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：聚合回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；加权求和、Borda 计分、并列名次与截断归 [AggKernel2]。
 */
class Agg2Stats2Recorder {

    private var rounds = 0
    private var ballots = 0
    private var items = 0
    private var truncated = 0
    private var groups = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: Agg2Mark2) {
        when (mark) {
            Agg2Mark2.ASSUMED -> assumed++
            Agg2Mark2.CLAMPED -> clamped++
            Agg2Mark2.INVALID -> invalid++
            Agg2Mark2.PLAIN -> Unit
        }
    }

    /** 上报一次 Borda 聚合回执。 */
    fun recordResult(result: Agg2Result2) {
        rounds++
        ballots += result.ballotCount
        items += result.items.size
        truncated += result.truncated
        groups += result.tieGroups
        bump(result.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Agg2Stats2 = Agg2Stats2(
        rounds = rounds,
        ballotCount = ballots,
        itemCount = items,
        truncatedCount = truncated,
        tieGroupCount = groups,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
