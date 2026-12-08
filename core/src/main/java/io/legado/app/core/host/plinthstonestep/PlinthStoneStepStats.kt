package io.legado.app.core.host.plinthstonestep

/**
 * 阶位分布汇总：统计一批间数落阶后的各阶条数、标准占比、最拥挤阶位与阶位跨度。
 * 适用条件：供概览与排序参考；空列表返回全零确定汇总，不抛异常、不返回 null。
 */
class PlinthStoneStepStats {

    /** 汇总结果数据类：阶位计数按五阶固定顺序展开；无样本时跨度取 0。 */
    data class Summary(
        val total: Int,                                  // 样本总数
        val valid: Int,                                  // 成功落阶条数
        val invalid: Int,                                // 落阶失败条数
        val standardCount: Int,                          // 标准间数条数
        val mergedCount: Int,                            // 偶数归并条数
        val standardRatio: Double,                       // 标准间数占成功样本比例
        val validRatio: Double,                          // 成功落阶占全量比例
        val tierCounts: Map<StepTier, Int>,              // 各阶条数
        val dominantTier: StepTier?,                     // 最拥挤阶位；空列表为 null 占位
        val lowestTier: StepTier?,                       // 序号最低的落阶
        val highestTier: StepTier?,                      // 序号最高的落阶
        val tierSpan: Int,                               // 最高与最低阶序号之差
        val mergedRatio: Double,                        // 偶数归并条数占成功样本比例
        val dominantLabel: String,                      // 最拥挤阶位文案；空列表为占位串
        val topErrorCode: StepErrorCode?,                // 出现最多的错误码；无失败为 null
        val errorCodes: Map<StepErrorCode, Int>           // 错误码分布
    )

    /**
     * 汇总入口：遍历落阶结果，按阶位分桶并统计标准间数与阶位跨度。
     * 最拥挤阶位取计数最大者；并列时按阶序号低者优先，保证结果确定可复现。
     */
    fun summarize(results: List<StepResult>): Summary {
        var valid = 0
        var invalid = 0
        var standardCount = 0
        var mergedCount = 0
        val tierCounts = mutableMapOf<StepTier, Int>()
        val errorCodes = mutableMapOf<StepErrorCode, Int>()

        // 先把五阶全部置零，避免上层取到缺失键。
        for (tier in StepTier.values()) {
            tierCounts[tier] = 0
        }

        var lowest: StepTier? = null
        var highest: StepTier? = null

        for (result in results) {
            when (result) {
                is StepResult.Ok -> {
                    valid += 1
                    val model = result.model
                    if (model.isStandard) {
                        standardCount += 1
                    } else {
                        mergedCount += 1
                    }
                    val tier = model.tier
                    tierCounts[tier] = (tierCounts[tier] ?: 0) + 1
                    // 逐样本刷新最低 / 最高阶：序号小者为最低，大者为最高。
                    val prevLowest = lowest
                    if (prevLowest == null || tier.index < prevLowest.index) {
                        lowest = tier
                    }
                    val prevHighest = highest
                    if (prevHighest == null || tier.index > prevHighest.index) {
                        highest = tier
                    }
                }
                is StepResult.Err -> {
                    invalid += 1
                    errorCodes[result.code] = (errorCodes[result.code] ?: 0) + 1
                }
            }
        }

        // 标准占比以成功样本为分母；无成功样本时置 0，避免除零。
        val standardRatio = if (valid == 0) 0.0 else standardCount.toDouble() / valid
        // 归并占比与标准占比互补，两者之和为 1（有成功样本时）。
        val mergedRatio = if (valid == 0) 0.0 else mergedCount.toDouble() / valid
        // 有效占比以全量为分母；全量为空时置 0，避免除零。
        val validRatio = if (results.isEmpty()) 0.0 else valid.toDouble() / results.size

        // 挑最拥挤阶位：遍历固定阶序，计数严格更大才替换；并列保留低阶。
        var dominant: StepTier? = null
        var bestCount = 0
        for (tier in StepTier.values()) {
            val count = tierCounts[tier] ?: 0
            if (count > bestCount) {
                bestCount = count
                dominant = tier
            }
        }

        // 阶位跨度：有成功样本时取最高减最低；空列表为 0。
        val lo = lowest
        val hi = highest
        val tierSpan = if (lo != null && hi != null) {
            hi.index - lo.index
        } else {
            0
        }

        // 出现最多的错误码：遍历错误码分桶取计数最大者；并列保留先出现者。
        var topErrorCode: StepErrorCode? = null
        var topErrCount = 0
        for ((code, count) in errorCodes) {
            if (count > topErrCount) {
                topErrCount = count
                topErrorCode = code
            }
        }
        val dominantLabel = dominant?.tierName ?: "无"

        return Summary(
            total = results.size,
            valid = valid,
            invalid = invalid,
            standardCount = standardCount,
            mergedCount = mergedCount,
            standardRatio = standardRatio,
            validRatio = validRatio,
            tierCounts = tierCounts,
            dominantTier = dominant,
            lowestTier = lowest,
            highestTier = highest,
            tierSpan = tierSpan,
            mergedRatio = mergedRatio,
            dominantLabel = dominantLabel,
            topErrorCode = topErrorCode,
            errorCodes = errorCodes
        )
    }
}
