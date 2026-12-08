package io.legado.app.core.host.dianweight

/**
 * 排序统计快照：合法条目数、方案标识与得分分布，字段不可变。
 * 为什么记录方案标识：两套权重切来切去时，快照要能说明这份分布是在哪套权重下算出的。
 */
data class WeightStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val schemeLabel: String,
    val topScore: Double,
    val worstScore: Double,
    val scoreSpread: Double,
    val avgScore: Double
) {

    companion object {

        /** 空快照：无合法条目时得分项为 0，方案标识记为未定。 */
        fun empty(scheme: WeightScheme): WeightStats {
            return WeightStats(0, 0, 0, scheme.label, 0.0, 0.0, 0.0, 0.0)
        }

        /**
         * 从榜单记录与原始条目汇总。
         * 为什么 invalid 用原始条目数减去榜单数：非法条目不进榜单，差额即被校验拦下的坏条目。
         */
        fun from(records: List<ScoreRecord>, totalInput: Int, scheme: WeightScheme): WeightStats {
            if (records.isEmpty()) {
                return empty(scheme).copy(total = totalInput, invalid = totalInput)
            }
            val scores: List<Double> = records.map { it.score }
            return WeightStats(
                total = totalInput,
                valid = records.size,
                invalid = totalInput - records.size,
                schemeLabel = scheme.label,
                topScore = scores.maxOrNull() ?: 0.0,
                worstScore = scores.minOrNull() ?: 0.0,
                scoreSpread = (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0),
                avgScore = scores.fold(0.0) { acc, next -> acc + next } / scores.size
            )
        }
    }
}
