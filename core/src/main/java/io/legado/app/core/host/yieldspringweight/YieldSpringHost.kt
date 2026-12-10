package io.legado.app.core.host.yieldspringweight

/**
 * 双权重排序 Host：按回弹系数与耗绳量两套权重给蒲团打分排序，并逐条拆出贡献占比。
 * 适用条件：回弹系数 0~1，耗绳量非负；越界值在入口截断，不抛异常。
 */
class YieldSpringHost {

    /**
     * 排序主入口。
     * 为什么打分与截断收口在本方法：归一化、两段加权与降序兜底只在这里算一遍，
     * 外部不就地改候选权重，保证同一批样本重复排序结果稳定可复现。
     * @param topK 取前 K 条；K≤0 视为不取上限，返回全部；K 大于样本数时返回全部。
     */
    fun rank(
        items: List<YieldSpringWeightItem>,
        scheme: YieldSpringScheme,
        topK: Int
    ): YieldSpringWeightReport {
        if (items.isEmpty()) {
            return YieldSpringWeightReport.empty(scheme)
        }

        // 耗绳量归一化需要最大值；最大值≤0 说明全部零耗绳，此时 ropeScore 统一记 1.0，防除零。
        val maxUsage = items.maxOf { it.ropeUsage.coerceAtLeast(0.0) }
        val usageNormalization = if (maxUsage <= 0.0) null else maxUsage

        val scored = items.map { item ->
            // 回弹截断到 [0,1]：非有限先落 0，越界回弹不参与放大，避免异常值垄断排序。
            val resilience = if (item.resilience.isFinite()) item.resilience.coerceIn(0.0, 1.0) else 0.0
            val usage = if (item.ropeUsage.isFinite()) item.ropeUsage.coerceAtLeast(0.0) else 0.0

            // 耗绳转正向得分：省绳得高分；零耗绳样本 ropeScore=1.0。
            val ropeScore = if (usageNormalization == null) {
                1.0
            } else {
                1.0 - usage / usageNormalization
            }

            val resiliencePart = scheme.resilienceWeight * resilience
            val ropePart = scheme.usageWeight * ropeScore
            val score = resiliencePart + ropePart

            // 贡献占比：综合分为 0 时两段都记 0.0，不再做 0/0 除法。
            val resilienceShare = if (score > 0.0) resiliencePart / score else 0.0
            val ropeShare = if (score > 0.0) ropePart / score else 0.0

            YieldSpringRankEntry(
                id = item.id,
                score = score,
                resiliencePart = resiliencePart,
                ropePart = ropePart,
                resilienceShare = resilienceShare,
                ropeShare = ropeShare,
                resilience = resilience,
                ropeUsage = usage,
                ropeScore = ropeScore
            )
        }

        // 排序：综合分降序；同分按 id 升序兜底，保证同批样本每次排序结果稳定可复现。
        val sorted = scored.sortedWith(
            compareByDescending<YieldSpringRankEntry> { it.score }.thenBy { it.id }
        )

        val limit = when {
            topK <= 0 -> sorted.size
            topK >= sorted.size -> sorted.size
            else -> topK
        }
        val entries = sorted.take(limit)

        return YieldSpringWeightReport(
            schemeKey = scheme.name,
            schemeLabel = scheme.label,
            totalItems = sorted.size,
            truncated = limit < sorted.size,
            entries = entries
        )
    }

    /** 方案权重对：回弹权重与省绳权重，供展示与复核，权重和恒为 1。 */
    fun schemeWeights(scheme: YieldSpringScheme): Pair<Double, Double> {
        return scheme.resilienceWeight to scheme.usageWeight
    }

    /** 单条候选的截断后视图：回弹截到 [0,1]、耗绳截到非负，与打分口径一致。 */
    fun normalizedItem(item: YieldSpringWeightItem): YieldSpringWeightItem {
        return YieldSpringWeightItem(
            id = item.id,
            resilience = if (item.resilience.isFinite()) item.resilience.coerceIn(0.0, 1.0) else 0.0,
            ropeUsage = if (item.ropeUsage.isFinite()) item.ropeUsage.coerceAtLeast(0.0) else 0.0
        )
    }

    /**
     * 贡献分解自检：两段占比都在 [0,1] 且合计≈1 视为通过。
     * 为什么在 Host 内做：占比是本模块算出来的，自检口径与计算口径同源，避免各写一套容差。
     */
    fun shareSanityCheck(entry: YieldSpringRankEntry): Boolean {
        val sharesOk = entry.resilienceShare in 0.0..1.0 && entry.ropeShare in 0.0..1.0
        val sumOk = kotlin.math.abs(entry.resilienceShare + entry.ropeShare - 1.0) <= 1e-9
        return sharesOk && sumOk
    }

    /** 榜首与次榜的分差：分差小说明前两名接近；不足两条回 0.0。 */
    fun topScoreGap(report: YieldSpringWeightReport): Double {
        if (report.entries.size < 2) {
            return 0.0
        }
        return report.entries[0].score - report.entries[1].score
    }

    /** 可选权重方案数：固定两套，供界面展示可切换档位。 */
    fun schemeCount(): Int = 2

    /** 候选池平均回弹系数：截断后求均值，空池回 0.0，供方案选型前摸底。 */
    fun averageResilience(items: List<YieldSpringWeightItem>): Double {
        if (items.isEmpty()) {
            return 0.0
        }
        return items.sumOf { it.resilience.coerceIn(0.0, 1.0) } / items.size
    }

    /** 候选池平均耗绳量：非负截断后求均值，空池回 0.0。 */
    fun averageUsage(items: List<YieldSpringWeightItem>): Double {
        if (items.isEmpty()) {
            return 0.0
        }
        return items.sumOf { it.ropeUsage.coerceAtLeast(0.0) } / items.size
    }

    /**
     * 同一批样本在两套方案下的榜首对比：便于看权重倾斜是否改变首选蒲团。
     * 任一套方案结果为空时，对应榜首 id 记空串，不抛异常。
     */
    fun compareTopOne(
        items: List<YieldSpringWeightItem>
    ): Map<YieldSpringScheme, String> {
        val balanced = rank(items, YieldSpringScheme.BALANCED, 1)
        val resilienceFirst = rank(items, YieldSpringScheme.RESILIENCE_FIRST, 1)
        return mapOf(
            YieldSpringScheme.BALANCED to balanced.entries.firstOrNull()?.id.orEmpty(),
            YieldSpringScheme.RESILIENCE_FIRST to resilienceFirst.entries.firstOrNull()?.id.orEmpty()
        )
    }
}
