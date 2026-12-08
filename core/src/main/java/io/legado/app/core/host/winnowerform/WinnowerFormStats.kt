package io.legado.app.core.host.winnowerform

/**
 * 箕身形制批次汇总。
 * 只统计已推算结果，不重新推算；空批次给出零值确定对象，不抛异常。
 */
data class WinnowerFormSummary(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val avgCapacity: Double,
    val minCapacity: Double,
    val capacityRange: Double,
    val maxStrip: Double,
    val stripPerLiter: Double,
    val bandCounts: Map<SizeBand, Int>,
    val codeBreakdown: Map<Int, Int>
)

object WinnowerFormStats {

    // 错误码计数：按 code 归堆，便于看出批次里哪一类尺寸问题最多。
    private fun tallyCode(results: List<WinnowerFormResult>): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (r in results) {
            bucket[r.code] = (bucket[r.code] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 汇总一批形制结果。
     * 合格样本才进容量均值与篾条最大值；不合格样本产物为 0，混入均值会拉低基线，故剔除。
     * 空批次：均值与最大值均置 0，避免除零。
     */
    fun summarize(results: List<WinnowerFormResult>): WinnowerFormSummary {
        val total = results.size
        val validResults = results.filter { it.code == FORM_OK }
        val valid = validResults.size
        val invalid = total - valid

        val avgCapacity = if (valid == 0) 0.0 else {
            // 均值=合格容量之和/合格条数；valid 已判非零，此处不除零。
            validResults.sumOf { it.capacityLiter } / valid
        }
        val minCapacity = if (valid == 0) 0.0 else validResults.minOf { it.capacityLiter }
        val maxStrip = if (valid == 0) 0.0 else {
            validResults.maxOf { it.stripUsageCm }
        }
        val capacityRange = if (valid == 0) 0.0 else {
            validResults.maxOf { it.capacityLiter } - minCapacity
        }
        // 每升粮耗篾：总篾长/总容量；总容量为 0 时记 0，避免除零。
        val totalCapacity = validResults.sumOf { it.capacityLiter }
        val stripPerLiter = if (totalCapacity <= 1e-12) 0.0 else {
            validResults.sumOf { it.stripUsageCm } / totalCapacity
        }
        // 档位归堆：只数合格样本，非法箕形容量为 0 会被误判成小箕，故先剔除。
        val bandCounts = LinkedHashMap<SizeBand, Int>()
        for (band in SizeBand.values()) {
            bandCounts[band] = 0
        }
        for (r in validResults) {
            val band = WinnowerFormHost.bandOf(r.capacityLiter)
            bandCounts[band] = (bandCounts[band] ?: 0) + 1
        }
        return WinnowerFormSummary(
            total = total,
            valid = valid,
            invalid = invalid,
            avgCapacity = avgCapacity,
            minCapacity = minCapacity,
            capacityRange = capacityRange,
            maxStrip = maxStrip,
            stripPerLiter = stripPerLiter,
            bandCounts = bandCounts,
            codeBreakdown = tallyCode(results)
        )
    }

    // 批次合格率：合格条数/总条数；空批次记 0，避免除零。
    fun passRate(results: List<WinnowerFormResult>): Double {
        if (results.isEmpty()) return 0.0
        return summarize(results).valid.toDouble() / results.size
    }

    // 指定档位条数：供报表单点核对；非法样本不计入任何档位。
    fun countOfBand(results: List<WinnowerFormResult>, band: SizeBand): Int =
        results.count { it.code == FORM_OK && WinnowerFormHost.bandOf(it.capacityLiter) == band }

    // 平均端重（kg）：合格样本容量折重后取均值；空批次记 0，避免除零。
    fun avgGrainWeight(results: List<WinnowerFormResult>): Double {
        val valid = results.filter { it.code == FORM_OK }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { WinnowerFormHost.grainWeightKg(it.capacityLiter) } / valid.size
    }
}
