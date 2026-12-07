package io.legado.app.core.host.bargeweight

// 船队批次统计：把一次排序结果汇总，供调度层看运力结构与榜首贡献来源。
// 设计上只做只读聚合，不修改原始评分；空批次也返回确定对象，不抛空指针。
data class BargeWeightStats(
    val total: Int,
    val schemeLabel: String,
    val avgScore: Double,
    val cargoContribSum: Double,
    val voyageContribSum: Double,
    val winnerId: String
)

class BargeWeightStatsHost {

    // 汇总入口：遍历全量评分，累算两项贡献与平均分，榜首取排名第一者。
    fun summarize(success: BargeWeightSuccess): BargeWeightStats {
        val scores = success.scores
        if (scores.isEmpty()) return emptyStats(success.scheme.label)

        var scoreSum = 0.0
        var cargoSum = 0.0
        var voyageSum = 0.0
        for (score in scores) {
            scoreSum += score.totalScore
            cargoSum += score.cargoContrib
            voyageSum += score.voyageContrib
        }

        return BargeWeightStats(
            total = scores.size,
            schemeLabel = success.scheme.label,
            avgScore = scoreSum / scores.size,
            cargoContribSum = cargoSum,
            voyageContribSum = voyageSum,
            winnerId = scores.firstOrNull()?.vesselId ?: ""
        )
    }

    // 载重贡献占总贡献比例：高于半数说明这批排序主要由载货量拉开差距。
    fun cargoContribShare(stats: BargeWeightStats): Double {
        val total = stats.cargoContribSum + stats.voyageContribSum
        if (total <= 1e-12) return 0.0
        return stats.cargoContribSum / total
    }

    // TopK 前列平均得分：对比不同方案前列强弱，判断方案是否把得力船推到前面。
    fun topKAverage(success: BargeWeightSuccess): Double {
        if (success.topK.isEmpty()) return 0.0
        var sum = 0.0
        for (score in success.topK) sum += score.totalScore
        return sum / success.topK.size
    }

    // 贡献分解是否守恒：两项贡献之和应等于总分，逐船校验可发现权重合成错位。
    fun decompositionBalanced(score: BargeScore): Boolean {
        val sum = score.cargoContrib + score.voyageContrib
        return kotlin.math.abs(sum - score.totalScore) <= 1e-9
    }

    // 某船是否进入前列；调度层据此判断要不要给该船加派货载。
    fun inTopK(success: BargeWeightSuccess, vesselId: String): Boolean {
        return success.topK.any { it.vesselId == vesselId }
    }

    // 前列得分占比：TopK 总分占全船队总分比例，越高说明运力向头部集中。
    fun topKScoreShare(success: BargeWeightSuccess): Double {
        var all = 0.0
        var top = 0.0
        for (score in success.scores) all += score.totalScore
        for (score in success.topK) top += score.totalScore
        if (all <= 1e-12) return 0.0
        return top / all
    }

    // 平均载重贡献：全船队每船载重项贡献均值，对比航程项看排序由哪一维主导。
    fun averageCargoContrib(success: BargeWeightSuccess): Double {
        if (success.scores.isEmpty()) return 0.0
        var sum = 0.0
        for (score in success.scores) sum += score.cargoContrib
        return sum / success.scores.size
    }

    // 头部集中度：榜首得分占全船队总分比例，过高说明调度过度依赖单船。
    fun concentrationTop1(success: BargeWeightSuccess): Double {
        var all = 0.0
        for (score in success.scores) all += score.totalScore
        if (all <= 1e-12 || success.scores.isEmpty()) return 0.0
        return success.scores.first().totalScore / all
    }

    // 两套方案榜首是否漂移：榜首船号不同说明排序结论对权重选择敏感。
    fun schemeWinnerDrift(
        first: BargeWeightSuccess,
        second: BargeWeightSuccess
    ): Boolean {
        val a = first.scores.firstOrNull()?.vesselId
        val b = second.scores.firstOrNull()?.vesselId
        return a != null && b != null && a != b
    }

    // 载重航程均衡度：两项贡献总量差的绝对值占比，越小说明双维越均衡。
    fun balanceIndex(stats: BargeWeightStats): Double {
        val total = stats.cargoContribSum + stats.voyageContribSum
        if (total <= 1e-12) return 0.0
        return kotlin.math.abs(stats.cargoContribSum - stats.voyageContribSum) / total
    }

    // 空批次确定对象：计数全零、榜首为空串，下游遍历不会踩空。
    private fun emptyStats(schemeLabel: String): BargeWeightStats {
        return BargeWeightStats(
            total = 0,
            schemeLabel = schemeLabel,
            avgScore = 0.0,
            cargoContribSum = 0.0,
            voyageContribSum = 0.0,
            winnerId = ""
        )
    }
}
