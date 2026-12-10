package io.legado.app.core.host.incensemoldform

/** 形制批量统计：只汇总成功条目，失败条目单独计数，避免把零值混入均值。 */
data class MoldFormStats(
    val total: Int,
    val successCount: Int,
    val failCount: Int,
    val totalPowderGrams: Double,
    val totalBurnMinutes: Double,
    val avgPowderGrams: Double,
    val avgBurnMinutes: Double,
    val avgPressTimes: Double,
    val failCodeBreakdown: Map<Int, Int>
)

/** 统计器：空列表返回全零确定对象，分母为零处直接记零，不产生 NaN。 */
class IncenseMoldFormStats {

    fun summarize(results: List<MoldFormResult>): MoldFormStats {
        val successes = results.filter { it.ok }
        val total = results.size
        val success = successes.size
        val fail = total - success

        val powderSum = successes.sumOf { it.powderGrams }
        val minutesSum = successes.sumOf { it.burnMinutes }
        val pressSum = successes.sumOf { it.pressTimes.toDouble() }

        val failCodes = HashMap<Int, Int>()
        for (r in results) {
            if (!r.ok) {
                failCodes[r.errorCode] = (failCodes[r.errorCode] ?: 0) + 1
            }
        }

        return MoldFormStats(
            total = total,
            successCount = success,
            failCount = fail,
            totalPowderGrams = powderSum,
            totalBurnMinutes = minutesSum,
            avgPowderGrams = divideOrZero(powderSum, success),
            avgBurnMinutes = divideOrZero(minutesSum, success),
            avgPressTimes = divideOrZero(pressSum, success),
            failCodeBreakdown = failCodes
        )
    }

    /** 平均用时：按成功条目燃时合计求均值；无成功条目时记零，禁止除零。 */
    fun averageMinutes(results: List<MoldFormResult>): Double {
        val s = summarize(results)
        return s.avgBurnMinutes
    }

    /** 平均粉量：用于比较两套篆模哪一枚更省粉；空集合记零。 */
    fun averagePowder(results: List<MoldFormResult>): Double {
        val s = summarize(results)
        return s.avgPowderGrams
    }

    /** 成功率：总条目为零时记零，避免报表出现除零噪声。 */
    fun successRate(results: List<MoldFormResult>): Double {
        if (results.isEmpty()) return 0.0
        return summarize(results).successCount.toDouble() / results.size
    }

    /** 汇总工具：分母非正返回零，所有均值口径统一走这里。 */
    private fun divideOrZero(numerator: Double, denominator: Int): Double {
        if (denominator <= 0) return 0.0
        return numerator / denominator
    }
}

/** 形制极值统计：粉量与燃时最小最大值，以及单毫米平均耗粉，看样本离散程度。 */
data class MoldFormExtremes(
    val minPowder: Double,
    val maxPowder: Double,
    val minMinutes: Double,
    val maxMinutes: Double,
    val avgPowderPerMm: Double
)

/** 极值统计器：只取成功条目；空样本返回全零确定对象。 */
class IncenseMoldFormExtremes {

    fun extremes(results: List<MoldFormResult>): MoldFormExtremes {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) {
            return MoldFormExtremes(0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val powder = ok.map { it.powderGrams }
        val minutes = ok.map { it.burnMinutes }
        val perMm = ok.map { MoldFormMath.powderPerMm(it.lineLengthMm, it.powderGrams) }.average()
        return MoldFormExtremes(
            minPowder = powder.minOrNull() ?: 0.0,
            maxPowder = powder.maxOrNull() ?: 0.0,
            minMinutes = minutes.minOrNull() ?: 0.0,
            maxMinutes = minutes.maxOrNull() ?: 0.0,
            avgPowderPerMm = perMm
        )
    }

    /** 粉量极差：最大减最小，样本少于两条记零，区分度不足时不强行给数。 */
    fun powderSpread(results: List<MoldFormResult>): Double {
        val e = extremes(results)
        return e.maxPowder - e.minPowder
    }

    /** 燃时极差：同口径，用于判断这批篆模燃时是否齐整。 */
    fun minutesSpread(results: List<MoldFormResult>): Double {
        val e = extremes(results)
        return e.maxMinutes - e.minMinutes
    }
}
