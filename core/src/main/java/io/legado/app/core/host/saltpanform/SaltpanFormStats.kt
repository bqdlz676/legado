package io.legado.app.core.host.saltpanform

/**
 * 形制汇总统计：只聚合 Host 已算完的结果，不重复套公式；
 * 所有除法都先判分母，分母为零返回 0，保证空批次与全非法批次也出确定对象。
 */
class SaltpanFormStats {

    /**
     * 批次汇总：合法池计入面积/存量/出盐/周期，非法池只计数不入均值；
     * 为什么非法池不入均值：负面积或 NaN 池参与平均会污染水深与周期口径。
     */
    fun summarize(inputs: List<SaltpanFormInput>): SaltpanFormSummary {
        val host = SaltpanFormHost()
        val results = inputs.map { host.compute(it) }
        val valid = results.filter { it.errorCode == ERR_OK }

        val totalArea = valid.sumOf { it.area }
        val totalVolume = valid.sumOf { it.brineVolumeM3 }
        val totalYield = valid.sumOf { host.dailyYieldKg(it) }
        val validCount = valid.size
        val invalidCount = results.size - validCount

        // 平均水深：按合法池数平分；没有合法池时记 0，不做零除。
        val avgDepth = if (validCount > 0) valid.sumOf { it.depth } / validCount else 0.0
        // 周期极值：周期为 −1 哨兵（蒸发停滞）的池不参与极值，避免把停滞误当长周期。
        val cyclePool = valid.filter { it.cycleDays >= 0.0 }
        val maxCycle = cyclePool.maxOfOrNull { it.cycleDays } ?: 0.0
        val minCycle = cyclePool.minOfOrNull { it.cycleDays } ?: 0.0
        // 整片滩涂单位面积出盐：总日盐量除总面积；面积为零时记 0。
        val overallYield = if (totalArea > 0.0) totalYield / totalArea else 0.0

        return SaltpanFormSummary(
            fieldCount = results.size,
            validCount = validCount,
            invalidCount = invalidCount,
            totalAreaM2 = totalArea,
            totalBrineVolumeM3 = totalVolume,
            totalDailyYieldKg = totalYield,
            avgDepthM = avgDepth,
            maxCycleDays = maxCycle,
            minCycleDays = minCycle,
            overallYieldPerAreaKg = overallYield
        )
    }

    /**
     * 错误码分布：按 code 计数；
     * 为什么单独出一张表：排产时先看哪类入参最集中，再决定补录入还是改兜底。
     */
    fun errorTally(results: List<SaltpanFormResult>): Map<Int, Int> {
        val tally = LinkedHashMap<Int, Int>()
        for (r in results) {
            tally[r.errorCode] = (tally[r.errorCode] ?: 0) + 1
        }
        return tally
    }

    /**
     * 批次合规率：合法池数除以总池数；空批次记 0；
     * 适用条件：只做滩涂内部排产注记，不对外承诺产量。
     */
    fun validRate(results: List<SaltpanFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val valid = results.count { it.errorCode == ERR_OK }
        return valid.toDouble() / results.size
    }

    /**
     * 挑出周期最长的合法池编号口径：返回周期最大的结果；
     * 为什么返回结果本身：调用方还要读面积与水深做归因，不必再回查输入表。
     */
    fun longestCyclePool(results: List<SaltpanFormResult>): SaltpanFormResult? {
        val cyclePool = results.filter { it.errorCode == ERR_OK && it.cycleDays >= 0.0 }
        return cyclePool.maxByOrNull { it.cycleDays }
    }

    /** 出盐档位分布：三档固定顺序出表，缺档补零；占比按合法池计。 */
    fun yieldBandTally(results: List<SaltpanFormResult>): List<BandRow> {
        val host = SaltpanFormHost()
        val valid = results.filter { it.errorCode == ERR_OK }
        val total = valid.size
        return YieldBand.values().map { band ->
            val count = valid.count { host.yieldBand(it) == band }
            val ratio = if (total > 0) count.toDouble() / total else 0.0
            BandRow(band, count, ratio)
        }
    }

    /** 水深档位分布：浅/中/深三档固定出表，供排产判断快结晶与蓄卤配比。 */
    fun depthBandTally(results: List<SaltpanFormResult>): Map<DepthBand, Int> {
        val host = SaltpanFormHost()
        val tally = LinkedHashMap<DepthBand, Int>()
        for (band in DepthBand.values()) {
            tally[band] = results.count { host.depthBand(it) == band }
        }
        return tally
    }

    /** 批次 N 日累计出盐 kg：只汇总合法池；天数非正记 0。 */
    fun projectedBatchYield(results: List<SaltpanFormResult>, days: Int): Double {
        val host = SaltpanFormHost()
        if (days <= 0) return 0.0
        return results.filter { it.errorCode == ERR_OK }
            .sumOf { host.projectedYieldKg(it, days) }
    }

    /** 临近起盐池数：可安排收池的合法池条数；停滞池不计入。 */
    fun nearHarvestCount(results: List<SaltpanFormResult>): Int {
        val host = SaltpanFormHost()
        return results.count { host.nearHarvest(it) }
    }

    /** 存量折盐总量 t：批次合法池折存盐量合计；供排产估算在手盐量。 */
    fun totalSaltReserveT(results: List<SaltpanFormResult>): Double {
        val host = SaltpanFormHost()
        return results.filter { it.errorCode == ERR_OK }.sumOf { host.saltReserveT(it) }
    }

    /** 平均周期日：剔除停滞哨兵与非法池；无合法周期记 0。 */
    fun avgCycleDays(results: List<SaltpanFormResult>): Double {
        val pool = results.filter { it.errorCode == ERR_OK && it.cycleDays >= 0.0 }
        return if (pool.isEmpty()) 0.0 else pool.map { it.cycleDays }.average()
    }

    /** 高产池条数：出盐档位为 HIGH 的合法池；用于复盘哪几口池撑住批次产量。 */
    fun highYieldCount(results: List<SaltpanFormResult>): Int {
        val host = SaltpanFormHost()
        return results.count { host.yieldBand(it) == YieldBand.HIGH }
    }
}
