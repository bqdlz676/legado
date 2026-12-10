package io.legado.app.core.host.ravineweight

/**
 * ravineweight 只读快照：排名全表、TopK、峰体原始度量、所用方案与归一化极值。
 * 全部字段为 val；无峰时排名与 TopK 为空表，不出现 null。
 */
data class RavineWeightStats(
    val error: WeightError,
    val scheme: WeightScheme,
    val bodies: List<PeakBody>,
    val ranked: List<WeightScore>,
    val topK: List<WeightScore>,
    val peakCount: Int,
    val volumeMax: Double,
    val slopeMax: Double,
    val topKThreshold: Double,
    val tieGroupCount: Int,
    val schemeLabel: String,
    val averageTotal: Double
) {
    /** 结果是否可用：OK 且至少有一个峰体。 */
    val isUsable: Boolean
        get() = error == WeightError.OK && peakCount > 0

    /** TopK 峰体编号列表，便于上层直接取卡片顺序。 */
    val topKIds: List<Int>
        get() = topK.map { it.bodyId }

    /** 得分是否都落在归一化区间；防护归一化除零后越界。 */
    val scoresInRange: Boolean
        get() = ranked.all {
            it.volumeScore in 0.0..1.001 &&
                it.slopeScore in 0.0..1.001 &&
                it.totalScore in 0.0..1.001
        }

    /** 排名是否按总分降序；同分以编号升序，保证结果可复现。 */
    val rankingSorted: Boolean
        get() = ranked.zipWithNext().all { (a, b) ->
            a.totalScore > b.totalScore ||
                (a.totalScore == b.totalScore && a.bodyId < b.bodyId)
        }

    /** 贡献分解是否守恒：两项绝对贡献之和等于总分（浮点容差内）。 */
    val decompositionConserved: Boolean
        get() = ranked.all {
            kotlin.math.abs(it.volumeContribution + it.slopeContribution - it.totalScore) <= 1e-9
        }
}
