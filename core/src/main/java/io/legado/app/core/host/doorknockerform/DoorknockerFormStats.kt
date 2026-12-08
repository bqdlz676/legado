package io.legado.app.core.host.doorknockerform

/**
 * 铺首形制统计层。
 * 口径：对一批形制计算结果做汇总与错误分流；空列表返回零值统计，不抛异常、不出 null。
 * 适用条件：只汇总 Host 产出的 Result，不重复做物理计算。
 */

/** 形制批次统计结果：合法/非法计数、均值与极值、错误码分布、超挂计数。 */
data class DoorknockerFormStats(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val avgWeightG: Double,
    val avgStrikeWidthMm: Double,
    val avgBeastWeightG: Double,
    val maxWeightG: Double,
    val maxPanelLoadKg: Double,
    val minMargin: Double,
    val overloadCount: Int,
    val errorBreakdown: Map<Int, Int>
) {

    companion object {

        /** 汇总主入口：空列表直接给零值统计，避免下游除零与空指针。 */
        fun summarize(results: List<DoorknockerFormResult>): DoorknockerFormStats {
            if (results.isEmpty()) {
                return zero()
            }
            val valid = results.filter { DoorknockerFormHost.isValid(it) }
            val errors = results.filter { !DoorknockerFormHost.isValid(it) }

            val avgWeight = average(valid.map { it.weightG })
            val avgWidth = average(valid.map { it.strikeWidthMm })
            val avgBeast = average(valid.map { it.beastWeightG })
            val maxWeight = valid.maxOfOrNull { it.weightG } ?: 0.0
            val maxLoad = valid.maxOfOrNull { it.panelLoadKg } ?: 0.0
            val minMargin = valid.minOfOrNull { it.margin } ?: 0.0
            val overload = valid.count { DoorknockerFormHost.isOverloaded(it) }

            // 错误码分布：按码值归桶，未出现的码值不进表，供来料问题归类。
            val breakdown = errors.groupingBy { it.status }.eachCount()

            return DoorknockerFormStats(
                total = results.size,
                validCount = valid.size,
                errorCount = errors.size,
                avgWeightG = avgWeight,
                avgStrikeWidthMm = avgWidth,
                avgBeastWeightG = avgBeast,
                maxWeightG = maxWeight,
                maxPanelLoadKg = maxLoad,
                minMargin = minMargin,
                overloadCount = overload,
                errorBreakdown = breakdown
            )
        }

        /** 合法率：合法条数 / 总条数；总条数为 0 时回 0，禁止除零。 */
        fun validRate(stats: DoorknockerFormStats): Double {
            if (stats.total == 0) {
                return 0.0
            }
            return stats.validCount.toDouble() / stats.total
        }

        /** 超挂率：超挂条数 / 合法条数；合法条数为 0 时回 0。 */
        fun overloadRate(stats: DoorknockerFormStats): Double {
            if (stats.validCount == 0) {
                return 0.0
            }
            return stats.overloadCount.toDouble() / stats.validCount
        }

        /** 指定错误码出现次数；表中缺该码值时记 0。 */
        fun errorCountOf(stats: DoorknockerFormStats, status: Int): Int {
            return stats.errorBreakdown[status] ?: 0
        }

        /** 批次是否全部合法：无错误且非空；空批次不算全合法，避免空单误判通过。 */
        fun allValid(stats: DoorknockerFormStats): Boolean {
            return stats.total > 0 && stats.errorCount == 0
        }

        /** 批次是否需要返工：存在超挂或非法入参即记需要返工。 */
        fun needsRework(stats: DoorknockerFormStats): Boolean {
            return stats.errorCount > 0 || stats.overloadCount > 0
        }

        /** 最重衔环克数：供用料采购按上限备料；无合法条目回 0。 */
        fun heaviestWeight(stats: DoorknockerFormStats): Double {
            return stats.maxWeightG
        }

        /** 兽面估重均值：与衔环均值对照，判断挂重主要来自兽面还是环身。 */
        fun avgBeastWeight(stats: DoorknockerFormStats): Double {
            return stats.avgBeastWeightG
        }

        /** 空批次零值统计：各项数值为 0，分布为空表。 */
        private fun zero(): DoorknockerFormStats {
            return DoorknockerFormStats(
                total = 0,
                validCount = 0,
                errorCount = 0,
                avgWeightG = 0.0,
                avgStrikeWidthMm = 0.0,
                avgBeastWeightG = 0.0,
                maxWeightG = 0.0,
                maxPanelLoadKg = 0.0,
                minMargin = 0.0,
                overloadCount = 0,
                errorBreakdown = emptyMap()
            )
        }

        /** 列表均值：空列表回 0，禁止除零；求和用 Double 累加，保留铸料核算精度。 */
        private fun average(values: List<Double>): Double {
            if (values.isEmpty()) {
                return 0.0
            }
            var sum = 0.0
            for (v in values) {
                sum += v
            }
            return sum / values.size
        }
    }
}
