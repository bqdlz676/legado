package io.legado.app.core.host.loadbearingweight

/**
 * 排序批次统计：有效条目上算均分与极值；非法条目单独计数。
 * 空结果或全非法时数值字段置零，Top 标识留空，不抛异常。
 */
data class LoadbearingweightStats(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    // 有效条目综合分均值
    val avgScore: Double,
    // 有效条目最高综合分
    val maxScore: Double,
    // 有效条目最低综合分
    val minScore: Double,
    // 排名第一的条目标识；无有效条目时为空串
    val topId: String,
    // 首名条目承重比回显，便于复核头名成色
    val topLoadRatio: Double,
    // 首名条目耗篾回显，同上
    val topConsumption: Double,
    // 得分极差：最高减最低，反映批次内方案区分度
    val scoreSpread: Double,
    val schemeCode: Int,
    // 方案名回显：与 schemeCode 对应，便于报表落字
    val schemeLabel: String
) {
    companion object {

        fun empty(schemeCode: Int): LoadbearingweightStats = LoadbearingweightStats(
            totalCount = 0,
            validCount = 0,
            invalidCount = 0,
            avgScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            topId = "",
            topLoadRatio = 0.0,
            topConsumption = 0.0,
            scoreSpread = 0.0,
            schemeCode = schemeCode,
            schemeLabel = ""
        )

        fun from(result: RankingResult): LoadbearingweightStats {
            val valid = result.entries.filter { it.errorCode == WeightErrorCode.OK }
            val invalid = result.entries.filter { it.errorCode != WeightErrorCode.OK }
            if (valid.isEmpty()) {
                return LoadbearingweightStats(
                    totalCount = result.entries.size,
                    validCount = 0,
                    invalidCount = invalid.size,
                    avgScore = 0.0,
                    maxScore = 0.0,
                    minScore = 0.0,
                    topId = "",
                    topLoadRatio = 0.0,
                    topConsumption = 0.0,
                    scoreSpread = 0.0,
                    schemeCode = result.schemeCode,
                    schemeLabel = result.schemeLabel
                )
            }
            // 均分：有效条目综合分求和除以条数
            val avg = valid.sumOf { it.score } / valid.size
            // 极值：得分高低各取一条；首名直接取排名第 1 的条目
            val max = valid.maxByOrNull { it.score }?.score ?: 0.0
            val min = valid.minByOrNull { it.score }?.score ?: 0.0
            val top = valid.firstOrNull { it.rank == 1 }
            // 得分极差：区分度低说明批次内方案接近，选型可再看耗篾细节
            val spread = max - min
            return LoadbearingweightStats(
                totalCount = result.entries.size,
                validCount = valid.size,
                invalidCount = invalid.size,
                avgScore = avg,
                maxScore = max,
                minScore = min,
                topId = top?.id ?: "",
                topLoadRatio = top?.loadRatio ?: 0.0,
                topConsumption = top?.consumption ?: 0.0,
                scoreSpread = spread,
                schemeCode = result.schemeCode,
                schemeLabel = result.schemeLabel
            )
        }
    }
}
