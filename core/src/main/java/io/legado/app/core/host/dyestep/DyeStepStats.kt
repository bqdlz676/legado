package io.legado.app.core.host.dyestep

/**
 * Stats：汇总一批落阶结果，给出五阶计数、占比与主阶。
 * 口径：非法结果（errorCode 非 0）不计入任何阶，只在 total 中占位，保证分布和为 1。
 */
class DyeStepStats {

    private val levels = DyeStepLevel.values()

    /** 汇总：counts 与 ratios 都按五阶齐全输出，空阶记 0，避免下游取空键。 */
    fun aggregate(outcomes: List<DyeStepOutcome>): DyeStepDistribution {
        val valid = outcomes.filter { it.errorCode == DyeStepCode.OK }
        val counts = LinkedHashMap<DyeStepLevel, Int>()
        for (level in levels) {
            counts[level] = 0
        }
        for (item in valid) {
            counts[item.level] = (counts[item.level] ?: 0) + 1
        }
        val ratios = LinkedHashMap<DyeStepLevel, Double>()
        for (level in levels) {
            val count = counts[level] ?: 0
            ratios[level] = if (valid.isEmpty()) 0.0 else count.toDouble() / valid.size
        }
        return DyeStepDistribution(
            total = outcomes.size,
            counts = counts,
            ratios = ratios
        )
    }

    /** 主阶：计数最多的一阶；并列时按阶序靠前的胜出，规则写死以保证幂等。 */
    fun dominant(distribution: DyeStepDistribution): DyeStepLevel? {
        if (distribution.total == 0) return null
        var best: DyeStepLevel? = null
        var bestCount = -1
        for (level in levels) {
            val count = distribution.counts[level] ?: 0
            if (count > bestCount) {
                bestCount = count
                best = level
            }
        }
        return best
    }

    /** 浓深合计：深阶与浓阶占比之和，供重色底纹判断整体染色偏重。 */
    fun heavyRatio(distribution: DyeStepDistribution): Double {
        val deep = distribution.ratios[DyeStepLevel.DEEP] ?: 0.0
        val rich = distribution.ratios[DyeStepLevel.RICH] ?: 0.0
        return deep + rich
    }

    /** 阶位均值：以阶序号加权平均，0..4；空样本返回 0，方便渲染层直接取色。 */
    fun averageOrdinal(outcomes: List<DyeStepOutcome>): Double {
        val valid = outcomes.filter { it.errorCode == DyeStepCode.OK }
        if (valid.isEmpty()) return 0.0
        var sum = 0.0
        for (item in valid) {
            sum += item.level.ordinal.toDouble()
        }
        return sum / valid.size
    }

    /** 阶位跨度：最大阶与最小阶序号之差，跨度大说明一批样本深浅参差，需分区配色。 */
    fun ordinalSpread(outcomes: List<DyeStepOutcome>): Int {
        val valid = outcomes.filter { it.errorCode == DyeStepCode.OK }
        if (valid.isEmpty()) return 0
        val ordinals = valid.map { it.level.ordinal }
        val maxOrdinal = ordinals.maxOrNull() ?: 0
        val minOrdinal = ordinals.minOrNull() ?: 0
        return maxOrdinal - minOrdinal
    }

    /** 素浅合计：低阶占比，判断整体染色偏淡还是偏浓。 */
    fun lightRatio(distribution: DyeStepDistribution): Double {
        val plain = distribution.ratios[DyeStepLevel.PLAIN] ?: 0.0
        val light = distribution.ratios[DyeStepLevel.LIGHT] ?: 0.0
        return plain + light
    }

    /** 指定阶的计数：空分布记 0，避免调用方取空键。 */
    fun countOf(distribution: DyeStepDistribution, level: DyeStepLevel): Int {
        return distribution.counts[level] ?: 0
    }

    /** 是否整体偏重：深浓合计过半即判为重色，供暖金辉光档位选择。 */
    fun isHeavy(distribution: DyeStepDistribution): Boolean {
        return heavyRatio(distribution) >= HEAVY_THRESHOLD
    }

    /** 批次画像：汇总主阶、均值阶位、跨度与偏重判定，字段齐全可供界面整批取用。 */
    fun profile(outcomes: List<DyeStepOutcome>): DyeBatchProfile {
        val dist = aggregate(outcomes)
        return DyeBatchProfile(
            total = dist.total,
            dominant = dominant(dist),
            averageOrdinal = averageOrdinal(outcomes),
            ordinalSpread = ordinalSpread(outcomes),
            heavy = isHeavy(dist)
        )
    }

    /** 非法计数：校验失败的条目数，不计入任何阶；空列表记 0。 */
    fun invalidCount(outcomes: List<DyeStepOutcome>): Int {
        return outcomes.count { it.errorCode != DyeStepCode.OK }
    }

    /** 族计数：按浅 / 中 / 重三族汇总，返回各族条目数，供按族铺色带。 */
    fun familyCounts(outcomes: List<DyeStepOutcome>): Map<DyeToneFamily, Int> {
        val host = DyeStepHost()
        val result = LinkedHashMap<DyeToneFamily, Int>()
        for (family in DyeToneFamily.values()) {
            result[family] = 0
        }
        for (item in outcomes) {
            if (item.errorCode != DyeStepCode.OK) continue
            val family = host.familyOf(item.level)
            result[family] = (result[family] ?: 0) + 1
        }
        return result
    }

    /** 阶位中位数：按阶序号排序取中间值，抗极值干扰，适合判断整体典型深浅。 */
    fun medianOrdinal(outcomes: List<DyeStepOutcome>): Double {
        val valid = outcomes.filter { it.errorCode == DyeStepCode.OK }
        if (valid.isEmpty()) return 0.0
        val sorted = valid.map { it.level.ordinal }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid].toDouble() else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    companion object {
        /** 偏重阈值：深浓合计达到一半即视为重色，阈值写死避免各处口径不一。 */
        private const val HEAVY_THRESHOLD = 0.5
    }
}
