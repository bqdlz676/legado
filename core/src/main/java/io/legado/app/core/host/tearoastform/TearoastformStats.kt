package io.legado.app.core.host.tearoastform

/**
 * 茶焙形制批次汇总宿主。
 * 只统计 errorCode 为正常的记录；错误记录单独计数并按错误码拆解，
 * 避免脏数据拉偏干茶量与炭耗均值。
 */
class TearoastformStats {

    /** 汇总一批推算结果；空列表返回全零统计，不抛异常。 */
    fun summarize(results: List<TearoastformResult>): TearoastformStatsSummary {
        val total = results.size
        val oks = results.filter { it.errorCode == TearoastformConst.OK }
        val errors = results.filter { it.errorCode != TearoastformConst.OK }

        val roastableSum = oks.sumOf { it.roastableTeaKg }
        val charcoalSum = oks.sumOf { it.charcoalKg }
        val roastableAvg = if (oks.isEmpty()) 0.0 else roastableSum / oks.size
        val charcoalAvg = if (oks.isEmpty()) 0.0 else charcoalSum / oks.size
        // 成茶得率 = 干茶量 / 鲜叶重；鲜叶重为 0 时该条不计入得率均值，防除零。
        val yieldValues = oks.mapNotNull { r ->
            if (r.input.freshLeafWeightKg > 0.0) {
                r.roastableTeaKg / r.input.freshLeafWeightKg
            } else {
                null
            }
        }
        val yieldAvg = if (yieldValues.isEmpty()) 0.0 else yieldValues.sum() / yieldValues.size
        val avgLoss = if (oks.isEmpty()) 0.0 else oks.sumOf { it.waterLossRate } / oks.size

        val minRoastable = oks.minOfOrNull { it.roastableTeaKg } ?: 0.0
        val maxRoastable = oks.maxOfOrNull { it.roastableTeaKg } ?: 0.0
        val minCharcoal = oks.minOfOrNull { it.charcoalKg } ?: 0.0
        val maxCharcoal = oks.maxOfOrNull { it.charcoalKg } ?: 0.0

        val small = oks.count { it.batchClass == TearoastformConst.CLASS_SMALL }
        val mid = oks.count { it.batchClass == TearoastformConst.CLASS_MID }
        val large = oks.count { it.batchClass == TearoastformConst.CLASS_LARGE }
        val reasonable = oks.count { isCharcoalReasonable(it) }

        val breakdown = errors.groupingBy { it.errorCode }.eachCount()

        return TearoastformStatsSummary(
            total = total,
            okCount = oks.size,
            errorCount = errors.size,
            roastableSumKg = roastableSum,
            roastableAvgKg = roastableAvg,
            roastableMinKg = minRoastable,
            roastableMaxKg = maxRoastable,
            charcoalSumKg = charcoalSum,
            charcoalAvgKg = charcoalAvg,
            charcoalMinKg = minCharcoal,
            charcoalMaxKg = maxCharcoal,
            yieldAvg = yieldAvg,
            avgLossRate = avgLoss,
            smallBatch = small,
            midBatch = mid,
            largeBatch = large,
            reasonableCharcoalCount = reasonable,
            errorCodeBreakdown = breakdown
        )
    }

    /** 合格占比：正常记录数 / 总数；空批次记 0，避免除零。 */
    fun passRatio(results: List<TearoastformResult>): Double {
        if (results.isEmpty()) return 0.0
        val ok = results.count { it.errorCode == TearoastformConst.OK }
        return ok.toDouble() / results.size
    }

    /** 某档级批次数；无记录返回 0。 */
    fun countOfClass(results: List<TearoastformResult>, batchClass: String): Int =
        results.count { it.errorCode == TearoastformConst.OK && it.batchClass == batchClass }

    /** 炭耗比均值：仅统计干茶量为正的记录，干茶量为 0 的条目不参与，防除零。 */
    fun avgCharcoalRatio(results: List<TearoastformResult>): Double {
        val usable = results.filter { it.errorCode == TearoastformConst.OK && it.roastableTeaKg > 0.0 }
        if (usable.isEmpty()) return 0.0
        return usable.sumOf { it.charcoalPerKgTea } / usable.size
    }

    /** 炭耗比是否合理：复用宿主同一口径，避免汇总与判定各写一套区间。 */
    private fun isCharcoalReasonable(result: TearoastformResult): Boolean {
        return result.charcoalPerKgTea >= TearoastformConst.CHARCOAL_RATIO_MIN &&
            result.charcoalPerKgTea <= TearoastformConst.CHARCOAL_RATIO_MAX
    }
}
