package io.legado.app.core.host.swallowstep

/**
 * 档位分布统计宿主：汇总多条轨迹的落阶结果，给出主档、切换次数与平均速率。
 * 为什么五档计数全部初始化：展示层按固定档位顺序渲染，缺档补 0 比缺 key 更稳。
 * 适用条件：报告来自同一 SwallowStepHost 口径；空列表返回零值对象，不抛异常。
 */
class SwallowStepStats {

    /** 主入口：计数 → 选主档 → 算切换次数与平均速率，一步出确定结果。 */
    fun summarize(reports: List<StepReport>): StepStats {
        // 空列表回零值对象，主档兜底 REST；适用条件：批次尚未产生判定结果。
        if (reports.isEmpty()) {
            return StepStats(emptyCounts(), StepLevel.REST, 0, 0.0, StepCode.EMPTY)
        }
        // 逐份报告累计各档次数；错误帧也有档位，计数仍计入分布。
        val counts = emptyCounts().toMutableMap()
        var speedSum = 0.0
        for (report in reports) {
            counts[report.level] = (counts[report.level] ?: 0) + 1
            speedSum += report.speed
        }
        val dominant = pickDominant(counts)
        val transitions = countTransitions(reports)
        val averageSpeed = speedSum / reports.size
        return StepStats(counts, dominant, transitions, averageSpeed, StepCode.OK)
    }

    /** 五档全量计数表：初始值 0，保证任何档位查得到，不会出现缺 key。 */
    private fun emptyCounts(): Map<StepLevel, Int> =
        StepLevel.values().associateWith { 0 }

    /** 选主档：计数最多者胜出；平票时取 code 较小的档位，结果稳定不随顺序漂移。 */
    private fun pickDominant(counts: Map<StepLevel, Int>): StepLevel {
        var best = StepLevel.REST
        var bestCount = -1
        for (level in StepLevel.values()) {
            val count = counts[level] ?: 0
            if (count > bestCount) {
                best = level
                bestCount = count
            }
        }
        return best
    }

    /** 切换次数：相邻两份报告档位不同即记一次；顺序敏感，按传入顺序相邻比较。 */
    private fun countTransitions(reports: List<StepReport>): Int {
        var transitions = 0
        for (index in 1 until reports.size) {
            if (reports[index - 1].level != reports[index].level) {
                transitions += 1
            }
        }
        return transitions
    }

    /** 某档占比：0~1；总报告数为 0 时回 0，避免除零。 */
    fun ratioOf(stats: StepStats, level: StepLevel): Double {
        val total = stats.counts.values.sum()
        if (total == 0) {
            return 0.0
        }
        return (stats.counts[level] ?: 0).toDouble() / total
    }

    /** 是否以快档为主：主档为翔或疾即视为快速活动，供告警与分组使用。 */
    fun isFastDominant(stats: StepStats): Boolean =
        stats.dominant == StepLevel.GLIDE || stats.dominant == StepLevel.RUSH

    /** 档位活跃度：主档 code 越大越活跃；用于排序，不参与落阶口径。 */
    fun activityCode(stats: StepStats): Int = stats.dominant.code

    /** 切换是否频繁：切换次数超过阈值视为躁动；阈值默认按轨迹条数折算。 */
    fun isRestless(stats: StepStats, threshold: Int = 3): Boolean =
        stats.transitionCount > threshold

    /** 各档占比表：每个档位占总报告数的比例，总和为 1（空表除外）。 */
    fun ratioTable(stats: StepStats): Map<StepLevel, Double> {
        val total = stats.counts.values.sum()
        if (total == 0) {
            return StepLevel.values().associateWith { 0.0 }
        }
        return stats.counts.mapValues { (_, value) -> value.toDouble() / total }
    }

    /** 慢档（栖/立）帧数：少动状态计数，供活跃度对比的低端口径。 */
    fun slowCount(stats: StepStats): Int =
        (stats.counts[StepLevel.REST] ?: 0) + (stats.counts[StepLevel.STAND] ?: 0)

    /** 快档（翔/疾）帧数：与 slowCount 互为两端，中间差额即为行档规模。 */
    fun fastCount(stats: StepStats): Int =
        (stats.counts[StepLevel.GLIDE] ?: 0) + (stats.counts[StepLevel.RUSH] ?: 0)

    /** 平均速率只读封装：与 summarize 同口径，避免调用方二次平均造成偏差。 */
    fun meanSpeed(stats: StepStats): Double = stats.averageSpeed

    /** 是否持续快速：主档为快档且切换次数少，视为稳定冲刺而非短时间爆发。 */
    fun isSustainedFast(stats: StepStats): Boolean =
        isFastDominant(stats) && stats.transitionCount <= 1

    /** 档位序列可读性描述：各档标签配计数，供质检报告直接落文字。 */
    fun describe(stats: StepStats): String {
        val parts = StepLevel.values().map { "${it.label}:${stats.counts[it] ?: 0}" }
        return parts.joinToString(" ")
    }

    /** 最活跃档：非零计数里 code 最大的档；全空兜底 REST。 */
    fun mostActiveLevel(stats: StepStats): StepLevel {
        val present = StepLevel.values().filter { (stats.counts[it] ?: 0) > 0 }
        return present.maxByOrNull { it.code } ?: StepLevel.REST
    }

    /** 是否单一档位：整批轨迹只落在一个档，行为最稳定，不随时间摆动。 */
    fun isSteady(stats: StepStats): Boolean = stats.counts.values.count { it > 0 } <= 1

    /** 档位切换率：切换次数除以报告条数；条数为 0 时回 0，避免除零。 */
    fun transitionRate(stats: StepStats): Double {
        val total = stats.counts.values.sum()
        if (total == 0) {
            return 0.0
        }
        return stats.transitionCount.toDouble() / total
    }

    /** 慢档占比：慢档帧数除以总帧数，与快档占比互补，两端相加不超过 1。 */
    fun slowRatio(stats: StepStats): Double {
        val total = stats.counts.values.sum()
        if (total == 0) {
            return 0.0
        }
        return slowCount(stats).toDouble() / total
    }
}
