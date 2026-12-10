package io.legado.app.core.host.spindleform

/**
 * 锭杆形制汇总（Stats 层）。
 *
 * 职责：对一批评估结果做聚合统计。全部为纯函数，不持有可变状态，
 * 重复调用同一批数据得到同一结果，保证幂等可复验。
 */
class SpindleFormStats {

    /** 汇总结果数据类：分项计数与极值并列，便于界面或报告直接取用。 */
    data class Summary(
        val totalCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        val totalOutputKg: Double,
        val averageTwistPerMeter: Double,
        val totalPowerWatt: Double,
        val maxOutputKg: Double,
        val minOutputKg: Double,
        val errorCodeBreakdown: Map<String, Int>
    )

    /**
     * 汇总一批锭杆模型。
     *
     * 统计口径：产量、捻度、动力只累计有效条目；无效条目计入错误码分布，
     * 不混入均值，避免零值兜底拉低整批指标。
     */
    fun summarize(models: List<SpindleFormModel>): Summary {
        var valid = 0
        var invalid = 0
        var totalOutput = 0.0
        var totalTwist = 0.0
        var totalPower = 0.0
        var maxOutput = 0.0
        var minOutput = Double.POSITIVE_INFINITY
        val breakdown = LinkedHashMap<String, Int>()

        for (model in models) {
            // 错误码分布逐条累加；同一错误码重复出现只在原键上计数。
            breakdown[model.errorCode] = breakdown.getOrDefault(model.errorCode, 0) + 1

            if (model.isValid) {
                valid += 1
                totalOutput += model.outputPerHourKg
                totalTwist += model.twistPerMeter
                totalPower += model.powerNeededWatt

                // 极值随有效条目滚动更新；首条有效条目直接成为当前极值。
                if (model.outputPerHourKg > maxOutput) maxOutput = model.outputPerHourKg
                if (model.outputPerHourKg < minOutput) minOutput = model.outputPerHourKg
            } else {
                invalid += 1
            }
        }

        // 无有效条目时极值记 0：正无穷兜底对下游无意义，显式归零更安全。
        if (valid == 0) minOutput = 0.0

        // 均值按有效条目数分摊；有效数为 0 时记 0，杜绝除零。
        val averageTwist = if (valid > 0) totalTwist / valid else 0.0

        return Summary(
            totalCount = models.size,
            validCount = valid,
            invalidCount = invalid,
            totalOutputKg = totalOutput,
            averageTwistPerMeter = averageTwist,
            totalPowerWatt = totalPower,
            maxOutputKg = maxOutput,
            minOutputKg = minOutput,
            errorCodeBreakdown = breakdown
        )
    }

    /**
     * 筛选有效锭杆中产量达到给定阈值的条目。
     * 阈值口径：只比较有效条目，无效条目即使兜底值为 0 也不会被误选。
     */
    fun filterByOutput(models: List<SpindleFormModel>, minOutputKg: Double): List<SpindleFormModel> {
        if (minOutputKg < 0.0) return emptyList()
        return models.filter { it.isValid && it.outputPerHourKg >= minOutputKg }
    }

    /**
     * 按错误码统计占比表。
     * 返回顺序与首次出现顺序一致，便于报告稳定排版；空批返回空表。
     */
    fun errorRatio(models: List<SpindleFormModel>): Map<String, Double> {
        val total = models.size
        if (total == 0) return emptyMap()
        val breakdown = summarize(models).errorCodeBreakdown
        val ratio = LinkedHashMap<String, Double>()
        for ((code, count) in breakdown) {
            ratio[code] = count.toDouble() / total
        }
        return ratio
    }

    /**
     * 有效锭占比：有效条目数除以总条数。
     * 空批记 0，不做除零；占比用于快速判断一批录入的可用程度。
     */
    fun validRatio(models: List<SpindleFormModel>): Double {
        if (models.isEmpty()) return 0.0
        val valid = models.count { it.isValid }
        return valid.toDouble() / models.size
    }

    /**
     * 单位产量动力（瓦/公斤）：总动力除以总产量。
     * 适用条件：只在有有效产量时计算；总产量为 0 时记 0，避免能量效率被零值淹没。
     */
    fun powerPerOutput(models: List<SpindleFormModel>): Double {
        val summary = summarize(models)
        if (summary.totalOutputKg <= 0.0) return 0.0
        return summary.totalPowerWatt / summary.totalOutputKg
    }

    /**
     * 产量分桶：低产 / 中产 / 高产三档计数。
     * 分桶口径与 Host 的 outputGrade 一致，避免统计层另立阈值。
     */
    fun outputBuckets(models: List<SpindleFormModel>): Map<String, Int> {
        val buckets = LinkedHashMap<String, Int>()
        buckets["低产"] = 0
        buckets["中产"] = 0
        buckets["高产"] = 0
        for (model in models) {
            if (!model.isValid) continue
            val grade = when {
                model.outputPerHourKg < SpindleFormConst.LOW_OUTPUT_KG -> "低产"
                model.outputPerHourKg < SpindleFormConst.HIGH_OUTPUT_KG -> "中产"
                else -> "高产"
            }
            buckets[grade] = buckets.getOrDefault(grade, 0) + 1
        }
        return buckets
    }

    /**
     * 取产量最高的前 N 条有效锭杆。
     * N 小于等于 0 返回空表；并列时保持原列表顺序，结果可复验。
     */
    fun topOutput(models: List<SpindleFormModel>, n: Int): List<SpindleFormModel> {
        if (n <= 0) return emptyList()
        return models.filter { it.isValid }
            .sortedByDescending { it.outputPerHourKg }
            .take(n)
    }

    /**
     * 汇总本批锭杆的动力结构：轻载 / 中载 / 重载计数。
     * 与产量桶分开统计，便于看出动力投入与产出是否匹配。
     */
    fun powerBuckets(models: List<SpindleFormModel>): Map<String, Int> {
        val buckets = LinkedHashMap<String, Int>()
        buckets["轻载"] = 0
        buckets["中载"] = 0
        buckets["重载"] = 0
        for (model in models) {
            if (!model.isValid) continue
            val grade = when {
                model.powerNeededWatt < LIGHT_POWER_W -> "轻载"
                model.powerNeededWatt < HEAVY_POWER_W -> "中载"
                else -> "重载"
            }
            buckets[grade] = buckets.getOrDefault(grade, 0) + 1
        }
        return buckets
    }

    /** 有效锭杆清单：保持原顺序，供下游只在有效条目上继续计算。 */
    fun validModels(models: List<SpindleFormModel>): List<SpindleFormModel> =
        models.filter { it.isValid }

    /** 无效锭杆清单：同样保持原顺序，供回查错误码与原始录入。 */
    fun invalidModels(models: List<SpindleFormModel>): List<SpindleFormModel> =
        models.filter { !it.isValid }

    /** 平均单锭产量：按有效条目分摊；无有效条目记 0，不除零。 */
    fun averageOutput(models: List<SpindleFormModel>): Double {
        val valid = validModels(models)
        if (valid.isEmpty()) return 0.0
        return valid.map { it.outputPerHourKg }.average()
    }

    /** 平均单锭需动力：口径与平均产量一致，只算有效条目。 */
    fun averagePower(models: List<SpindleFormModel>): Double {
        val valid = validModels(models)
        if (valid.isEmpty()) return 0.0
        return valid.map { it.powerNeededWatt }.average()
    }

    /** 捻度极差：有效条目中最高捻度减最低捻度；不足两条记 0。 */
    fun twistSpread(models: List<SpindleFormModel>): Double {
        val valid = validModels(models)
        if (valid.size < 2) return 0.0
        return valid.maxOf { it.twistPerMeter } - valid.minOf { it.twistPerMeter }
    }

    private companion object {
        /** 轻载动力阈值，与 Host 内口径一致。 */
        const val LIGHT_POWER_W = 0.5

        /** 重载动力阈值，与 Host 内口径一致。 */
        const val HEAVY_POWER_W = 2.0
    }
}
