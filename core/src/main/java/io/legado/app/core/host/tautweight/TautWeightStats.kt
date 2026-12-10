package io.legado.app.core.host.tautweight

/**
 * 排序宿主统计快照：批次、返回条数、两套方案调用桶、最近方案与平均复合分。
 * data class 自带 copy/equals/hashCode，统计件不手写。
 */
data class TautWeightStats(
    val lists: Int,            // 成功进入打分的批次
    val returned: Int,         // 最近一次实际返回条数
    val rejected: Int,         // 落 Failed 或 Empty 的批次
    val balancedCalls: Int,     // 均衡方案调用桶
    val saverCalls: Int,       // 省皮优先方案调用桶
    val lastScheme: String,    // 最近方案名，无记录记空串
    val lastTopK: Int,         // 最近请求 K
    val lastAverageComposite: Double // 最近一批平均复合分，无记录记 NaN
) {
    /** 快照即自身：外部读到的就是宿主当前值。 */
    fun snapshot(): TautWeightStats = this

    /** 两方案调用合计；应与 lists 相等，可用于自检方案桶有无漏记。 */
    fun schemeTotal(): Int = balancedCalls + saverCalls

    /** 省皮方案占比；无记录记零，不除零。 */
    fun saverShare(): Double = if (schemeTotal() == 0) 0.0 else
        saverCalls.toDouble() / schemeTotal().toDouble()

    /** 均衡方案占比；与省皮占比互补，无记录记零。 */
    fun balancedShare(): Double = if (schemeTotal() == 0) 0.0 else
        balancedCalls.toDouble() / schemeTotal().toDouble()

    /** 平均返回条数：累计返回除以批次数；无记录记零。 */
    fun averageReturned(): Double = if (lists == 0) 0.0 else returned.toDouble() / lists.toDouble()

    /** 拒绝率：Failed 与 Empty 占全部提交之比；无记录记零，不除零。 */
    fun rejectRate(): Double {
        val total = lists + rejected
        return if (total == 0) 0.0 else rejected.toDouble() / total.toDouble()
    }

    /** 全部提交批次：成功批次加拒绝批次，供总量核对。 */
    fun totalCalls(): Int = lists + rejected

    /** 是否尚无任何提交；空态判断直取本函数，不外部比较计数。 */
    fun isEmpty(): Boolean = totalCalls() == 0

    /** 最近方案是否为均衡方案；无记录记否。 */
    fun lastSchemeIsBalanced(): Boolean = lastScheme == WeightScheme.BALANCED.label

    /** 是否出现过均衡方案调用。 */
    fun hasBalanced(): Boolean = balancedCalls > 0

    /** 是否出现过省皮方案调用。 */
    fun hasSaver(): Boolean = saverCalls > 0

    /** 最近请求 K 是否为正；无记录记否。 */
    fun lastTopKPositive(): Boolean = lastTopK > 0

    /** 最近方案名直取；无记录为空串，不返回 null。 */
    fun lastSchemeOrEmpty(): String = lastScheme

    companion object {
        /** 空态：计数全零，方案名空串，平均分记 NaN，不用 null 占位。 */
        val Empty = TautWeightStats(0, 0, 0, 0, 0, "", 0, Double.NaN)
    }
}
