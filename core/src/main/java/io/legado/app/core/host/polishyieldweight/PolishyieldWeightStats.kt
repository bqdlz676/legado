package io.legado.app.core.host.polishyieldweight

/**
 * 双权重排序统计件：汇总排序调用次数、失败次数、批次总量、首尾分数、平均分数与首尾批次。
 * 为什么保留方案名：同一批粮在两套方案下名次可能互换，复盘时要知道极值来自哪套口径。
 */
data class PolishyieldWeightStats(
    val samples: Int,
    val failedSamples: Int,
    val totalBatches: Int,
    val bestScore: Double,
    val worstScore: Double,
    val avgScore: Double,
    val bestId: String,
    val worstId: String,
    val schemeLabel: String
) {

    /** 快照方法：返回自身作为不可变读数；宿主累计变化后另取新快照。 */
    fun snapshot(): PolishyieldWeightStats = this

    companion object {
        /** 空态常量：尚无排序时的确定基线，对外不出现 null。 */
        val Empty: PolishyieldWeightStats = PolishyieldWeightStats(
            samples = 0,
            failedSamples = 0,
            totalBatches = 0,
            bestScore = 0.0,
            worstScore = 0.0,
            avgScore = 0.0,
            bestId = "",
            worstId = "",
            schemeLabel = ""
        )
    }
}
