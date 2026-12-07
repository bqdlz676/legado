package io.legado.app.core.host.raincloakform

/**
 * 形制批量汇总。
 * 为什么 Stats 只吃 Model 不重复算：汇总口径与测算口径分离，避免两套公式漂移；
 * 适用条件：入参列表可为空，空表返回零值汇总，不抛异常、不返回 null。
 */
class RaincloakformStats {

    /**
     * 汇总结果快照。
     * 样本总数与有效/无效分开记：一批脏数据里有几件成形、几件被退回，是排程第一关心的数。
     */
    data class Summary(
        val sampleCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        val avgBodyLength: Double,
        val avgShoulderWidth: Double,
        val avgHemSpread: Double,
        val avgCoverage: Double,
        val avgGrass: Double,
        val avgEffective: Double,
        val maxEffective: Double,
        val minEffective: Double,
        // 整体覆盖面利用率：有效遮雨面合计 / 披覆面积合计，衡量料子有没有白花
        val coverRatio: Double,
        // 大雨可挡件数：rainGrade == 3 的成形蓑衣数量
        val heavyRainCount: Int,
        // 错误码分布：key 为错误码，value 为命中件数，便于定位批量退回的主因
        val errorCodeTally: Map<Int, Int>
    )

    /**
     * 汇总一批测算结果。
     * 分母一律取有效条目数；无有效条目时各均值返 0.0、覆盖率返 0.0，先判分母再除，杜绝除零。
     */
    fun summarize(items: List<RaincloakformModel>): Summary {
        // 空表直接返零值：不调 sumOf 上空集合，避免均值口径走默认 0 之外的意外分支
        if (items.isEmpty()) {
            return Summary(0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, emptyMap())
        }
        val valid = items.filter { it.isValid }
        // 全为非法入参时：计数保留，计算字段归零，错误码分布照常统计
        if (valid.isEmpty()) {
            return Summary(
                sampleCount = items.size,
                validCount = 0,
                invalidCount = items.size,
                avgBodyLength = 0.0,
                avgShoulderWidth = 0.0,
                avgHemSpread = 0.0,
                avgCoverage = 0.0,
                avgGrass = 0.0,
                avgEffective = 0.0,
                maxEffective = 0.0,
                minEffective = 0.0,
                coverRatio = 0.0,
                heavyRainCount = 0,
                errorCodeTally = tallyErrors(items)
            )
        }

        val n = valid.size.toDouble()
        val coverageSum = valid.sumOf { it.coverageArea }
        val grassSum = valid.sumOf { it.grassBundles }
        val effectiveSum = valid.sumOf { it.effectiveCover }
        // 整体覆盖率用总和相除而非各件覆盖率平均：单件小衣权重大时，平均覆盖率会高估整体利用率
        val coverRatio = if (coverageSum > 0.0) effectiveSum / coverageSum else 0.0
        val maxEff = valid.maxOf { it.effectiveCover }
        val minEff = valid.minOf { it.effectiveCover }
        // 大雨件数只在成形件里数，退回件不计入可交付档位
        val heavyRainCount = valid.count { it.rainGrade == 3 }

        return Summary(
            sampleCount = items.size,
            validCount = valid.size,
            invalidCount = items.size - valid.size,
            avgBodyLength = valid.sumOf { it.bodyLength } / n,
            avgShoulderWidth = valid.sumOf { it.shoulderWidth } / n,
            avgHemSpread = valid.sumOf { it.hemSpread } / n,
            avgCoverage = coverageSum / n,
            avgGrass = grassSum / n,
            avgEffective = effectiveSum / n,
            maxEffective = maxEff,
            minEffective = minEff,
            coverRatio = coverRatio.coerceIn(0.0, 1.0),
            heavyRainCount = heavyRainCount,
            errorCodeTally = tallyErrors(items)
        )
    }

    // 单件料子利用率：供测试与上层快速查一件蓑衣的折算效率；分母为披覆面积，先判零再除
    fun utilization(item: RaincloakformModel): Double {
        if (!item.isValid || item.coverageArea <= 0.0) return 0.0
        return (item.effectiveCover / item.coverageArea).coerceIn(0.0, 1.0)
    }

    // 单位面积耗草：束/平方厘米，衡量编缀疏密；面积为零时返 0，避免脏样本拉低均值
    fun grassDensity(item: RaincloakformModel): Double {
        if (!item.isValid || item.coverageArea <= 0.0) return 0.0
        return item.grassBundles / item.coverageArea
    }

    // 错误码台账：逐件记码，同码累加；非法件才入账，成形件不占 key
    private fun tallyErrors(items: List<RaincloakformModel>): Map<Int, Int> {
        val tally = LinkedHashMap<Int, Int>()
        for (item in items) {
            if (!item.isValid) {
                tally[item.errorCode] = (tally[item.errorCode] ?: 0) + 1
            }
        }
        return tally
    }

    // 成形件平均侧隙：侧隙宽侧面漏雨多，单列一项供版型迭代参考；无成形件返 0
    fun averageSideGap(items: List<RaincloakformModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.sideGap } / valid.size.toDouble()
    }

    // 成形件平均侧缝斜长：缀合工序按斜长估用线；空表返 0，先判分母
    fun averageSeamLength(items: List<RaincloakformModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.seamLength } / valid.size.toDouble()
    }

    // 领口贴合度均值：衡量一批蓑衣领口是否普遍敞口；空表返 0
    fun averageNeckFit(items: List<RaincloakformModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.neckFit } / valid.size.toDouble()
    }

    // 雨量档台账：成形件按 1/2/3 分桶，供排程看各档可交付量
    fun gradeTally(items: List<RaincloakformModel>): Map<Int, Int> {
        val tally = LinkedHashMap<Int, Int>()
        for (item in items) {
            if (item.isValid) {
                tally[item.rainGrade] = (tally[item.rainGrade] ?: 0) + 1
            }
        }
        return tally
    }

    // 草种选用台账：按推荐草种分桶，备料环节照单领料
    fun grassKindTally(items: List<RaincloakformModel>): Map<String, Int> {
        val tally = LinkedHashMap<String, Int>()
        for (item in items) {
            if (item.isValid) {
                tally[item.grassKind] = (tally[item.grassKind] ?: 0) + 1
            }
        }
        return tally
    }

    // 单件单位覆盖面耗草：束/平方厘米，覆盖面为零时返 0，避免脏样本拉低均值
    fun grassPerCover(item: RaincloakformModel): Double {
        if (!item.isValid || item.effectiveCover <= 0.0) return 0.0
        return item.grassBundles / item.effectiveCover
    }
}
