package io.legado.app.core.host.drawspanweight

/**
 * 排序批量统计结果：只汇总有效条目，非法条目计入 invalid 但不进均值与榜首。
 * 空批量时各均值回落零值、榜首回落空串，保证调用方拿到确定对象而不是 null。
 */
data class DrawspanweightStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val averageScore: Double,
    val topId: String,
    val topScore: Double,
    val averageTensionShare: Double,
    val averageWearShare: Double,
    val scheme: String
)

/**
 * 排序统计归集器：输入一批排序模型，输出合计、均值、榜首与两段占比均值。
 * 均值一律先判分母为零再除，避免空批或全非法时出现除零。
 */
class DrawspanweightStatsCollector {

    /** 归集一批模型的合计、均值与榜首；先按有效/非法分流再求均值，避免非法脏值拉偏均值口径。 */
    fun tally(items: List<DrawspanweightModel>, scheme: String): DrawspanweightStats {
        val total = items.size
        var valid = 0
        var invalid = 0
        var totalScore = 0.0
        var totalTensionShare = 0.0
        var totalWearShare = 0.0
        var topId = ""
        var topScore = 0.0

        for (item in items) {
            if (item.isValid()) {
                valid += 1
                totalScore += item.score
                totalTensionShare += item.tensionShare
                totalWearShare += item.wearShare
                // 榜首取名次第一；未赋名次时取得分最高者。
                val isTop = item.rank == 1 || (topId.isEmpty() && item.score > topScore)
                if (isTop) {
                    topId = item.id
                    topScore = item.score
                }
            } else {
                invalid += 1
            }
        }

        val averageScore = if (valid > 0) totalScore / valid else 0.0
        val averageTensionShare = if (valid > 0) totalTensionShare / valid else 0.0
        val averageWearShare = if (valid > 0) totalWearShare / valid else 0.0

        return DrawspanweightStats(
            total = total,
            valid = valid,
            invalid = invalid,
            averageScore = averageScore,
            topId = topId,
            topScore = topScore,
            averageTensionShare = averageTensionShare,
            averageWearShare = averageWearShare,
            scheme = scheme
        )
    }

    // 废品率：非法条目占比；空批量回落零，语义为“没有可判样本”。
    fun rejectRate(items: List<DrawspanweightModel>): Double {
        if (items.isEmpty()) return 0.0
        return tally(items, SCHEME_BALANCED).invalid.toDouble() / items.size
    }

    // 榜首条目：名次第一的有效条目；无有效条目回落空模型，不返 null。
    fun topEntry(items: List<DrawspanweightModel>): DrawspanweightModel? {
        for (item in items) {
            if (item.isValid() && item.rank == 1) {
                return item
            }
        }
        var best: DrawspanweightModel? = null
        for (item in items) {
            if (item.isValid() && (best == null || item.score > best.score)) {
                best = item
            }
        }
        return best
    }

    // 高张力件数：张力效率达 0.8 的有效条目计数，供射远组挑械。
    fun highTensionCount(items: List<DrawspanweightModel>): Int {
        var count = 0
        for (item in items) {
            if (item.isValid() && item.tension >= 0.8) {
                count += 1
            }
        }
        return count
    }

    // 省弦占比均值：有效条目省弦段占比均值；空批回落零，分母先判零。
    fun averageWearShare(items: List<DrawspanweightModel>): Double {
        return tally(items, SCHEME_BALANCED).averageWearShare
    }

    // 张力占比均值：有效条目张力段占比均值；空批回落零，分母先判零。
    fun averageTensionShare(items: List<DrawspanweightModel>): Double {
        return tally(items, SCHEME_BALANCED).averageTensionShare
    }
}
