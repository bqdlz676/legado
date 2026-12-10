package io.legado.app.core.host.inkcakeform

// 批次统计主机：只汇总已出注记的结果；非法条目计入 invalidCount，不参与均值与极值。
object InkcakeformStats {

    // 汇总结果：各字段在空批次时取零值，不返 null。
    data class FormSummary(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val avgConcentration: Double,
        val medianConcentration: Double,
        val totalWritableChars: Double,
        val avgCharsPerEntry: Double,
        val avgEvaporation: Double,
        val minConcentration: Double,
        val maxConcentration: Double,
        val highBandCount: Int,
        val midBandCount: Int,
        val lowBandCount: Int,
        val reasonTally: Map<Int, Int>
    )

    // 浓度分档：高 / 中 / 低三带，边界值按高位归属（恰等于高位记高，恰等于低位记低）。
    private fun bandOf(concentration: Double): Int {
        return when {
            concentration >= FormConstants.HIGH_CONCENTRATION -> 2
            concentration < FormConstants.LOW_CONCENTRATION -> 0
            else -> 1
        }
    }

    // 中位数：偶数条取中间两项均值；空批次记 0。为什么用中位数：批次存在极端浓墨时均值被拉高，
    // 中位数更能代表整批墨色的中心位置。
    private fun medianOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    // 错误码台账：按 code 计数，供报表定位是尺寸、圈数还是水量问题集中。
    private fun tallyReasons(outcomes: List<FormOutcome>): Map<Int, Int> {
        return outcomes.filter { !it.ok }
            .groupingBy { it.code }
            .eachCount()
    }

    // 汇总入口：先过滤合法条目，再求均值、中位数与极值；空批次各量记零。
    fun summarize(outcomes: List<FormOutcome>): FormSummary {
        val valid = outcomes.filter { it.ok }.map { it.measure }
        val total = outcomes.size
        val invalid = total - valid.size
        if (valid.isEmpty()) {
            return FormSummary(total, 0, invalid, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0, tallyReasons(outcomes))
        }
        val concentrations = valid.map { it.concentration }
        val avgConc = concentrations.average()
        val medianConc = medianOf(concentrations)
        val totalChars = valid.sumOf { it.writableChars }
        val avgChars = totalChars / valid.size
        val avgEvap = valid.map { it.evaporationRatio }.average()
        val minConc = concentrations.min()
        val maxConc = concentrations.max()
        val bands = valid.map { bandOf(it.concentration) }
        return FormSummary(
            total,
            valid.size,
            invalid,
            avgConc,
            medianConc,
            totalChars,
            avgChars,
            avgEvap,
            minConc,
            maxConc,
            bands.count { it == 2 },
            bands.count { it == 1 },
            bands.count { it == 0 },
            tallyReasons(outcomes)
        )
    }

    // 批次浓度极差：用于对比两批墨色分布宽窄；空批次记 0。
    fun concentrationSpread(outcomes: List<FormOutcome>): Double {
        val valid = outcomes.filter { it.ok }.map { it.measure.concentration }
        if (valid.isEmpty()) return 0.0
        return valid.max() - valid.min()
    }

    // 高带占比：合法条目中浓墨带的比例；空批次记 0。为什么单列占比：清单页只看浓墨倾向。
    fun highBandShare(outcomes: List<FormOutcome>): Double {
        val summary = summarize(outcomes)
        if (summary.validCount == 0) return 0.0
        return summary.highBandCount.toDouble() / summary.validCount
    }

    // 两批次对比：按平均浓度排序，返回 1 / 0 / -1；均值相等返回 0，保证排序幂等稳定。
    fun compareByConcentration(left: FormSummary, right: FormSummary): Int {
        return when {
            left.avgConcentration > right.avgConcentration -> 1
            left.avgConcentration < right.avgConcentration -> -1
            else -> 0
        }
    }

    // 单条浓度是否入高带：供清单行内打标，口径与批次分档一致。
    fun isHighBand(concentration: Double): Boolean = concentration >= FormConstants.HIGH_CONCENTRATION

    // 合法率：合法条目占比；空批次记 0，避免除零。
    fun validRatio(outcomes: List<FormOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return summarize(outcomes).validCount.toDouble() / outcomes.size
    }

    // 蒸发损耗极差：对比两批研磨失水宽窄；空批次记 0。
    fun evaporationSpread(outcomes: List<FormOutcome>): Double {
        val valid = outcomes.filter { it.ok }.map { it.measure.evaporationRatio }
        if (valid.isEmpty()) return 0.0
        return valid.max() - valid.min()
    }

    // 浓度分档文案：高 / 中 / 低三带取中文标签，口径与批次分档一致。
    fun bandLabel(concentration: Double): String {
        return when {
            concentration >= FormConstants.HIGH_CONCENTRATION -> "浓墨带"
            concentration < FormConstants.LOW_CONCENTRATION -> "淡墨带"
            else -> "中墨带"
        }
    }
}
