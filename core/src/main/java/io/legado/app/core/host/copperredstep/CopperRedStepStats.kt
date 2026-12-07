package io.legado.app.core.host.copperredstep

// Stats 对一批落阶结果做分布与转折统计：各阶计数、平均阶位、相邻读数阶位跳变次数。
// 为什么非法读数不参与平均阶位：错误码样是兜底阶，参与平均会把真实气氛强弱拉偏。
// 适用条件：输入为 Host.classify 的产物；纯函数，重复调用结果一致。

/** 五阶计数明细，顺序与 CopperRedStep 枚举一致。 */
data class CopperRedStepDistribution(
    val oxidation: Int,
    val lightReduction: Int,
    val mediumReduction: Int,
    val heavyReduction: Int,
    val strongReduction: Int,
    val invalidCount: Int
)

/** 批次分阶汇总：分布、平均阶位、相邻跳变次数、五阶是否都出现过。 */
data class CopperRedStepBatchSummary(
    val distribution: CopperRedStepDistribution,
    val meanStageIndex: Double,
    val transitionCount: Int,
    val allStagesCovered: Boolean
)

/** 分阶聚合器。 */
class CopperRedStepStats {

    /** 汇总整批落阶；空批返回全零摘要，不抛异常、不除零。 */
    fun summarize(outputs: List<CopperRedStepOutput>): CopperRedStepBatchSummary {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        val invalid = outputs.size - valid.size

        val dist = CopperRedStepDistribution(
            oxidation = valid.count { it.step == CopperRedStep.OXIDATION },
            lightReduction = valid.count { it.step == CopperRedStep.LIGHT_REDUCTION },
            mediumReduction = valid.count { it.step == CopperRedStep.MEDIUM_REDUCTION },
            heavyReduction = valid.count { it.step == CopperRedStep.HEAVY_REDUCTION },
            strongReduction = valid.count { it.step == CopperRedStep.STRONG_REDUCTION },
            invalidCount = invalid
        )

        val meanIndex = if (valid.isEmpty()) 0.0 else valid.map { it.stageIndex }.average()

        // 跳变：相邻两个合法落阶阶位不同即记一次；非法样打断序列，前后不跨它计数。
        val transition = countTransitions(valid)

        val covered = dist.oxidation > 0 && dist.lightReduction > 0 &&
            dist.mediumReduction > 0 && dist.heavyReduction > 0 && dist.strongReduction > 0

        return CopperRedStepBatchSummary(
            distribution = dist,
            meanStageIndex = round2(meanIndex),
            transitionCount = transition,
            allStagesCovered = covered
        )
    }

    /** 主气氛阶：合法样中计数最多的一阶；平票时按枚举顺序取靠前（更偏氧化）的一阶。 */
    fun dominantStep(outputs: List<CopperRedStepOutput>): CopperRedStep? {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.isEmpty()) return null
        return CopperRedStep.values().maxByOrNull { stage ->
            valid.count { it.step == stage }
        }
    }

    /** 还原侧样占比：轻还原及以上阶位的合法样比例；空批返回 0。 */
    fun reductionRatio(outputs: List<CopperRedStepOutput>): Double {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.isEmpty()) return 0.0
        val reduced = valid.count { it.stageIndex >= CopperRedStep.LIGHT_REDUCTION.stageIndex }
        return round2(reduced.toDouble() / valid.size)
    }

    /** 还原最深样（阶位索引最大）；无合法样返回 null。 */
    fun strongestReduction(outputs: List<CopperRedStepOutput>): CopperRedStepOutput? {
        return outputs.filter { it.errorCode == CopperRedStepError.OK }.maxByOrNull { it.stageIndex }
    }

    /** 氧化最强样（阶位索引最小）；无合法样返回 null。 */
    fun mostOxidized(outputs: List<CopperRedStepOutput>): CopperRedStepOutput? {
        return outputs.filter { it.errorCode == CopperRedStepError.OK }.minByOrNull { it.stageIndex }
    }

    /**
     * 反向摆动次数：相邻走向先偏还原再偏氧化（或相反）记一次来回。
     * 为什么单列：单纯跳变次数高不一定是气氛不稳，来回摆动才是窑火反复，复盘要看这个数。
     */
    fun reversalCount(outputs: List<CopperRedStepOutput>): Int {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.size < 3) return 0
        var reversals = 0
        var prevDirection = 0
        for (i in 1 until valid.size) {
            val gap = valid[i].stageIndex - valid[i - 1].stageIndex
            val direction = when {
                gap > 0 -> 1
                gap < 0 -> -1
                else -> 0
            }
            if (direction != 0 && prevDirection != 0 && direction != prevDirection) {
                reversals += 1
            }
            if (direction != 0) prevDirection = direction
        }
        return reversals
    }

    /** 指定阶位的合法样占比；空批返回 0。 */
    fun stageShare(outputs: List<CopperRedStepOutput>, stage: CopperRedStep): Double {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.isEmpty()) return 0.0
        val count = valid.count { it.step == stage }
        return round2(count.toDouble() / valid.size)
    }

    /** 首尾合法阶位；空批两侧返回 null，供烧成曲线起点终点标注。 */
    fun firstAndLast(outputs: List<CopperRedStepOutput>): Pair<CopperRedStepOutput?, CopperRedStepOutput?> {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.isEmpty()) return null to null
        return valid.first() to valid.last()
    }

    /** 氧化段样占比：仅 OXIDATION 一阶计入；空批返回 0。 */
    fun oxidationRatio(outputs: List<CopperRedStepOutput>): Double {
        return stageShare(outputs, CopperRedStep.OXIDATION)
    }

    /** 重还原及以上样计数：深还原段盯火重点，单独列出便于排班看火。 */
    fun heavyReductionCount(outputs: List<CopperRedStepOutput>): Int {
        return outputs.count {
            it.errorCode == CopperRedStepError.OK &&
                it.stageIndex >= CopperRedStep.HEAVY_REDUCTION.stageIndex
        }
    }

    /** 合法样阶位跨度：最高阶位减最低阶位；不足两个合法样返回 0。 */
    fun stageIndexSpread(outputs: List<CopperRedStepOutput>): Int {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.size <= 1) return 0
        return valid.maxOf { it.stageIndex } - valid.minOf { it.stageIndex }
    }

    /**
     * 气氛均衡度：1 减去最大单阶占比。越接近 1 说明五阶分布越散，越接近 0 说明气氛集中在一阶。
     * 为什么用这个口径：复盘一窑气氛是否走全五段，单看计数不够直观，均衡度可跨窑口比较。
     */
    fun balanceScore(outputs: List<CopperRedStepOutput>): Double {
        val valid = outputs.filter { it.errorCode == CopperRedStepError.OK }
        if (valid.isEmpty()) return 0.0
        val maxShare = CopperRedStep.values().maxOf { stage ->
            valid.count { it.step == stage }.toDouble() / valid.size
        }
        return round2(1.0 - maxShare)
    }

    private fun countTransitions(valid: List<CopperRedStepOutput>): Int {
        var count = 0
        for (i in 1 until valid.size) {
            if (valid[i - 1].step != valid[i].step) {
                count += 1
            }
        }
        return count
    }

    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
