package io.legado.app.core.host.sealpatternweight

/** 排序结果统计：均分、平均燃时、平均粉量、省粉率（粉量低于样本均值的条目占比）。 */
data class WeightStats(
    val total: Int,
    val averageScore: Double,
    val averageMinutes: Double,
    val averageGrams: Double,
    val savingRate: Double,
    val schemeLabel: String
)

/** 统计器：空样本返回全零；均值与占比分母为零时记零，不抛异常。 */
class SealPatternWeightStats {

    fun summarize(result: WeightResult): WeightStats {
        val ranked = result.ranked
        val total = ranked.size
        if (total == 0) {
            return WeightStats(
                total = 0,
                averageScore = 0.0,
                averageMinutes = 0.0,
                averageGrams = 0.0,
                savingRate = 0.0,
                schemeLabel = result.scheme.label
            )
        }

        val avgScore = ranked.map { it.score }.average()
        val finiteMinutes = ranked.map { it.minutes }.filter { it.isFinite() }
        val finiteGrams = ranked.map { it.grams }.filter { it.isFinite() }
        val avgMinutes = if (finiteMinutes.isEmpty()) 0.0 else finiteMinutes.average()
        val avgGrams = if (finiteGrams.isEmpty()) 0.0 else finiteGrams.average()

        // 省粉率：粉量不超过样本均值的条目占比；坏数据不参与均值口径。
        val savingCount = ranked.count { it.grams.isFinite() && it.grams <= avgGrams }
        val savingRate = savingCount.toDouble() / total

        return WeightStats(
            total = total,
            averageScore = avgScore,
            averageMinutes = avgMinutes,
            averageGrams = avgGrams,
            savingRate = savingRate,
            schemeLabel = result.scheme.label
        )
    }

    /** 榜单平均贡献分解：时长段平均占比，供复盘方案是否偏向时长。 */
    fun averageMinutesShare(result: WeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        return result.ranked.map { it.minutesShare }.average()
    }

    /** 榜单平均粉量段占比，与时长段占比互补，二者之和应趋近 1。 */
    fun averagePowderShare(result: WeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        return result.ranked.map { it.powderShare }.average()
    }

    /** 榜首与榜尾分差：分差过小说明候选同质化，排序区分度不足，需换指标再评。 */
    fun scoreSpread(result: WeightResult): Double {
        if (result.ranked.size < 2) return 0.0
        val top = result.ranked.first().score
        val bottom = result.ranked.last().score
        return top - bottom
    }

    /** 综合分最小值：空列表记零。 */
    fun minScore(result: WeightResult): Double =
        result.ranked.minByOrNull { it.score }?.score ?: 0.0

    /** 综合分最大值：空列表记零。 */
    fun maxScore(result: WeightResult): Double =
        result.ranked.maxByOrNull { it.score }?.score ?: 0.0

    /** 榜首集中度：榜首分占全量分之和的比例；总分近零时记零，避免除零。 */
    fun topConcentration(result: WeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        val sum = result.ranked.sumOf { it.score }
        if (sum <= 1e-12) return 0.0
        return result.ranked.first().score / sum
    }

    /** 优选档条数：供快速判断这批候选整体成色。 */
    fun preferredCount(result: WeightResult): Int =
        result.ranked.count { RankBand.of(it.score) == RankBand.PREFERRED }

    /** 贡献分解平衡度：时长段与粉量段占比之差的均值，越小两指标贡献越均衡。 */
    fun shareBalance(result: WeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        return result.ranked.map { Math.abs(it.minutesShare - it.powderShare) }.average()
    }

    /** 综合分中位数：样本偏少时分位参考；空列表记零。 */
    fun medianScore(result: WeightResult): Double {
        if (result.ranked.isEmpty()) return 0.0
        val sorted = result.ranked.map { it.score }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 名次连续性自检：false 说明排序编号有缺口或重复，需复查排序逻辑。 */
    fun ranksContinuous(result: WeightResult): Boolean =
        WeightMath.ranksContinuous(result.ranked.map { it.rank })
}
