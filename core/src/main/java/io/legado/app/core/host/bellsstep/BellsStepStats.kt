package io.legado.app.core.host.bellsstep

/**
 * 节拍阶统计层：对一批落阶结果做分布、均值与相邻阶起伏统计。
 * 口径：只有 code 为 0 的有效条目参与均值与分布；无效条目单独计数。
 * 空输入返回全零确定对象。
 */
class BellsStepStats {

    /** 汇总结果：分布按五阶枚举逐项入账，缺失阶记 0。 */
    data class Summary(
        val total: Int,
        val validCount: Int,
        val invalidCount: Int,
        val averageBpm: Double,
        val dominant: BellsStepTier?,
        val distribution: Map<BellsStepTier, Int>,
        val transitions: Int,
        val invalidCodes: Map<Int, Int>
    ) {
        /** 空批次判定。 */
        val isEmpty: Boolean get() = total == 0

        /** 有效占比：全空时记 0。 */
        val validRatio: Double
            get() = if (total == 0) 0.0 else validCount.toDouble() / total
    }

    /** 汇总入口：单遍扫描完成计数、累加、分布与相邻阶跃迁。 */
    fun summarize(results: List<BellsStepResult>): Summary {
        if (results.isEmpty()) {
            return Summary(0, 0, 0, 0.0, null, emptyMap(), 0, emptyMap())
        }
        var valid = 0
        var invalid = 0
        var bpmSum = 0.0
        var transitions = 0
        var prevTier: BellsStepTier? = null
        val dist = mutableMapOf<BellsStepTier, Int>()
        val invalidCodes = mutableMapOf<Int, Int>()
        for (r in results) {
            if (r.ok) {
                valid += 1
                bpmSum += r.bpm
                dist[r.tier] = (dist[r.tier] ?: 0) + 1
                if (prevTier != null && prevTier != r.tier) {
                    transitions += 1
                }
                prevTier = r.tier
            } else {
                invalid += 1
                invalidCodes[r.code] = (invalidCodes[r.code] ?: 0) + 1
                prevTier = null
            }
        }
        val avg = if (valid == 0) 0.0 else bpmSum / valid
        val dominant = dist.entries.maxByOrNull { it.value }?.key
        return Summary(
            total = results.size,
            validCount = valid,
            invalidCount = invalid,
            averageBpm = avg,
            dominant = dominant,
            distribution = dist.toMap(),
            transitions = transitions,
            invalidCodes = invalidCodes.toMap()
        )
    }

    /** 单阶出现次数：未出现返回 0，便于界面直接取档。 */
    fun countOf(summary: Summary, tier: BellsStepTier): Int =
        summary.distribution[tier] ?: 0

    /** 节奏起伏总览：跃迁次数越多说明段落速度切换越频繁。 */
    fun motionLabel(transitions: Int): String = when {
        transitions <= 0 -> "平稳"
        transitions <= 2 -> "小幅起伏"
        transitions <= 5 -> "起伏明显"
        else -> "频繁变速"
    }

    /** 阶序中位描述：按有效条目阶序均值回落到最近的阶，供概览文案使用。 */
    fun medianTier(results: List<BellsStepResult>): BellsStepTier? {
        val valid = results.filter { it.ok }.map { it.tier.index }
        if (valid.isEmpty()) return null
        val sorted = valid.sorted()
        val mid = sorted[sorted.size / 2]
        return BellsStepTier.byIndex(mid)
    }

    /** 全场最慢阶：有效条目中阶序最小者；空表返回 null。 */
    fun slowestTier(results: List<BellsStepResult>): BellsStepTier? =
        results.filter { it.ok }.minByOrNull { it.tier.index }?.tier

    /** 全场最快阶：有效条目中阶序最大者；空表返回 null。 */
    fun fastestTier(results: List<BellsStepResult>): BellsStepTier? =
        results.filter { it.ok }.maxByOrNull { it.tier.index }?.tier

    /** 平均阶距：相邻跃迁的阶距均值；无跃迁记 0。 */
    fun averageGap(transitions: List<BellsStepTransition>): Double {
        if (transitions.isEmpty()) return 0.0
        return transitions.map { it.gap }.average()
    }

    /** 跃迁是否全部相邻：true 表示节奏平滑，无跨阶急转。 */
    fun allAdjacent(transitions: List<BellsStepTransition>): Boolean =
        transitions.all { it.isAdjacent }

    /** 有效阶序序列：便于回放段落速度走向；无效条目跳过。 */
    fun tierSequence(results: List<BellsStepResult>): List<BellsStepTier> =
        results.filter { it.ok }.map { it.tier }

    /** 有效 BPM 清单：供明细列表回放每条速度。 */
    fun validBpms(results: List<BellsStepResult>): List<Double> =
        results.filter { it.ok }.map { it.bpm }

    /** 全场 BPM 跨度：最快与最慢之差；无有效条目记 0。 */
    fun bpmSpan(results: List<BellsStepResult>): Double {
        val valid = validBpms(results)
        if (valid.isEmpty()) return 0.0
        return (valid.maxOrNull() ?: 0.0) - (valid.minOrNull() ?: 0.0)
    }

    /** 错误码分布释义：与 Host.explain 同口径。 */
    fun codeLabel(code: Int): String = when (code) {
        BellsStepCode.OK -> "有效"
        BellsStepCode.ERR_NAN -> "BPM 缺失"
        BellsStepCode.ERR_NEGATIVE -> "BPM 为负"
        BellsStepCode.ERR_EXTREME -> "极巨 BPM"
        else -> "未知"
    }
}
