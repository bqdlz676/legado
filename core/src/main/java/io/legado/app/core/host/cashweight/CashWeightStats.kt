package io.legado.app.core.host.cashweight

/**
 * 统计快照：批次/计分条目/驳回条目/降级与失败批次/方案切换次数/最近榜首分。
 * 纯 data class，不手写 copy/equals/hashCode；快照不可变，上层只读。
 */
data class CashWeightStats(
    val totalBatches: Int,
    val scoredItems: Int,
    val rejectedItems: Int,
    val degradedBatches: Int,
    val emptyBatches: Int,
    val failedBatches: Int,
    val schemeSwitches: Int,
    val lastSchemeLabel: String,
    val lastTopScore: Double,
) {
    /** 收成不可变快照：展示层读快照，不读累加器内部可变字段。 */
    fun snapshot(): CashWeightStats = this

    companion object {
        val Empty = CashWeightStats(0, 0, 0, 0, 0, 0, 0, "枚数优先", 0.0)
    }
}

/** 统计累加器：Host 每次结算后喂一条批次；本层不承诺线程安全，调用方串行喂入。 */
class CashWeightStatsAccumulator {
    private var batches = 0
    private var scored = 0
    private var rejected = 0
    private var degraded = 0
    private var empty = 0
    private var failed = 0
    private var switches = 0
    private var lastScheme = CashWeightScheme.BY_COUNT.label
    private var topScore = 0.0

    /** 批次入账：按合法/非法条目累加分项；有驳回记一次降级批次。 */
    fun record(batch: CashWeightBatch) {
        batches += 1
        scored += batch.validCount
        rejected += batch.rejected.size
        if (batch.rejected.isNotEmpty()) degraded += 1
        lastScheme = batch.scheme.label
        topScore = batch.ranked.firstOrNull()?.score ?: 0.0
    }

    /** 空批入账：单列 empty，不计条目，避免与失败批混算。 */
    fun recordEmpty() {
        empty += 1
        batches += 1
    }

    /** 失败入账：按错误码单列 failed，不计条目。 */
    fun recordFail(error: CashWeightError) {
        failed += 1
        batches += 1
        if (error == CashWeightError.E_EMPTY) empty += 1
    }

    /** 方案切换入账：只记次数与最近方案标签，不回溯历史榜单。 */
    fun recordSwitch(scheme: CashWeightScheme) {
        switches += 1
        lastScheme = scheme.label
    }

    /** 汇总当前计数为不可变快照；分项与合计同源。 */
    fun snapshot(): CashWeightStats = CashWeightStats(
        totalBatches = batches,
        scoredItems = scored,
        rejectedItems = rejected,
        degradedBatches = degraded,
        emptyBatches = empty,
        failedBatches = failed,
        schemeSwitches = switches,
        lastSchemeLabel = lastScheme,
        lastTopScore = topScore,
    )

    /** 清空全部计数，回落到与 Empty 等价的零态。 */
    fun reset() {
        batches = 0
        scored = 0
        rejected = 0
        degraded = 0
        empty = 0
        failed = 0
        switches = 0
        lastScheme = CashWeightScheme.BY_COUNT.label
        topScore = 0.0
    }
}
