package io.legado.app.core.host.bambooraftform

/**
 * 竹筏形制汇总 Stats（bambooraftform）。
 *
 * 对一批核定结果做聚合：根数、体积、载重的合计与极值，以及合法/非法计数。
 * 为什么汇总单独成类：Host 只回答单条形制，排期与备料要看整批，聚合口径集中在一处，
 * 避免各调用方各写一套平均/极值而口径漂移。
 */

/** 整批发批汇总结果；空批时计数为 0、数值为 0.0，不抛异常。 */
data class BambooRaftFormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val totalPoles: Int,
    val totalDisplacementM3: Double,
    val totalRatedLoadKg: Double,
    val maxRatedLoadKg: Double,
    val minRatedLoadKg: Double,
    val avgRatedLoadKg: Double,
) {
    companion object {
        /** 空批兜底：全部归零，供下游图表与排序直接使用。 */
        fun empty(): BambooRaftFormStats =
            BambooRaftFormStats(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

object BambooRaftFormStatsHost {

    /**
     * 聚合一批形制结果。
     *
     * 口径：只对合法结果累计根数、体积、载重；非法结果计入 invalid 但不参与数值合计，
     * 以免一条越界输入把整批均值拖偏。极值与平均也只在合法结果里取。
     */
    fun summarize(results: List<BambooRaftFormResult>): BambooRaftFormStats {
        if (results.isEmpty()) return BambooRaftFormStats.empty()

        var valid = 0
        var invalid = 0
        var totalPoles = 0
        var totalVolume = 0.0
        var totalLoad = 0.0
        var maxLoad = 0.0
        var minLoad = Double.POSITIVE_INFINITY

        for (result in results) {
            val validItem = result.errorCode == BambooRaftFormModel.CODE_OK
            if (validItem) {
                valid += 1
                totalPoles += result.poleCount
                totalVolume += result.displacementM3
                totalLoad += result.ratedLoadKg
                if (result.ratedLoadKg > maxLoad) maxLoad = result.ratedLoadKg
                if (result.ratedLoadKg < minLoad) minLoad = result.ratedLoadKg
            } else {
                invalid += 1
            }
        }

        val avgLoad = if (valid > 0) totalLoad / valid else 0.0
        // 全批非法时极值没有参照系，归零而非保留无穷值，防止下游比较出现 NaN。
        val finalMin = if (valid > 0) minLoad else 0.0
        val finalMax = if (valid > 0) maxLoad else 0.0

        return BambooRaftFormStats(
            total = results.size,
            valid = valid,
            invalid = invalid,
            totalPoles = totalPoles,
            totalDisplacementM3 = totalVolume,
            totalRatedLoadKg = totalLoad,
            maxRatedLoadKg = finalMax,
            minRatedLoadKg = finalMin,
            avgRatedLoadKg = avgLoad,
        )
    }

    /** 合法占比：非法批返回 0.0；调用方可据此判断这批料是否够格进入下一道工序。 */
    fun validRatio(results: List<BambooRaftFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val stats = summarize(results)
        return if (stats.total == 0) 0.0 else stats.valid.toDouble() / stats.total
    }

    /** 按载重分档统计各档筏次数；非法结果不计入任何一档。 */
    fun bucketByClass(results: List<BambooRaftFormResult>): Map<String, Int> {
        val buckets = HashMap<String, Int>()
        for (result in results) {
            if (result.errorCode != BambooRaftFormModel.CODE_OK) continue
            val klass = BambooRaftFormHost.loadClassOf(result).label
            buckets[klass] = (buckets[klass] ?: 0) + 1
        }
        return buckets
    }

    /** 指定档位的载重合计（千克）；无该档料返回 0.0。 */
    fun loadTotalOfClass(results: List<BambooRaftFormResult>, klass: LoadClass): Double {
        var sum = 0.0
        for (result in results) {
            if (result.errorCode != BambooRaftFormModel.CODE_OK) continue
            if (BambooRaftFormHost.loadClassOf(result) == klass) sum += result.ratedLoadKg
        }
        return sum
    }

    /** 重载档占合法筏次的比例；无合法料返回 0.0，禁除零。 */
    fun heavyRatio(results: List<BambooRaftFormResult>): Double {
        val stats = summarize(results)
        if (stats.valid == 0) return 0.0
        val heavy = bucketByClass(results)[LoadClass.HEAVY.label] ?: 0
        return heavy.toDouble() / stats.valid
    }

    /** 单批平均每根竹杆承载的载重（千克/根）；无合法结果或无竹根时返回 0.0，禁除零。 */
    fun avgLoadPerPole(results: List<BambooRaftFormResult>): Double {
        val stats = summarize(results)
        if (stats.valid == 0 || stats.totalPoles == 0) return 0.0
        return stats.totalRatedLoadKg / stats.totalPoles
    }
}
