package io.legado.app.core.host.poundrateweight

/**
 * 双权重排序快照：条目数、头名、方案与均分的扁平形态，供统计层只读引用。
 */
data class PoundRateWeightStats(
    val count: Int,
    val topId: String,
    val schemeLabel: String,
    val avgScore: Double,
    val isValid: Boolean
) {

    /** 快照自身：不可变 data class，返回 this。 */
    fun snapshot(): PoundRateWeightStats = this

    companion object {
        /** 空快照：计数 0、头名留空、无效态占位。 */
        val Empty = PoundRateWeightStats(0, "", "", 0.0, false)
    }
}
