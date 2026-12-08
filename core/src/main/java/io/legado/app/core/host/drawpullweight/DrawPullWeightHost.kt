package io.legado.app.core.host.drawpullweight

import kotlin.math.isFinite

/**
 * 双权重排序 Host：校验 → 批次内归一化 → 加权打分 → 贡献分解 → TopK。
 * 二阶影响：归一化只在本批内进行，跨批比较综合分不成立，Stats 层不得跨批求均值。
 */
class DrawPullWeightHost {

    /**
     * 排序入口：scheme 可切；K 由调用方在取 TopK 时约束。
     * 拒收条目带原因码保留在 rejected，不计入排序，不抛异常。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme): WeightResult {
        val valid = mutableListOf<WeightItem>()
        val rejected = mutableListOf<WeightRejected>()
        items.forEach { item ->
            val reason = rejectReason(item)
            if (reason == WEIGHT_CODE_OK) {
                valid.add(item)
            } else {
                rejected.add(
                    WeightRejected(
                        item = item,
                        reasonCode = reason,
                        reason = WEIGHT_REASON_MESSAGES[reason] ?: "未知拒收",
                    )
                )
            }
        }
        // 工时批次内归一化：工时越低越好；全批工时而同时区间退化为零，给中性分 50.0。
        val laborMin = valid.minOfOrNull { it.laborMin } ?: 0.0
        val laborMax = valid.maxOfOrNull { it.laborMin } ?: 0.0
        val range = laborMax - laborMin
        val entries = valid.map { item ->
            val laborScore = if (range <= 0.0) {
                NEUTRAL_SCORE
            } else {
                100.0 * (laborMax - item.laborMin) / range
            }
            val opennessScore = item.openness
            // 两线原始加权贡献：权重 × 归一化分，综合分为两者之和。
            val opennessContribution = scheme.weightOpenness * opennessScore
            val laborContribution = scheme.weightLabor * laborScore
            val composite = opennessContribution + laborContribution
            // 贡献分解：两线对综合分的占比；综合分为零时两线各半，避免除零。
            val opennessShare: Double
            val laborShare: Double
            if (composite > 0.0) {
                opennessShare = opennessContribution / composite
                laborShare = laborContribution / composite
            } else {
                opennessShare = 0.5
                laborShare = 0.5
            }
            WeightEntry(
                id = item.id,
                opennessScore = opennessScore,
                laborScore = laborScore,
                opennessContribution = opennessContribution,
                laborContribution = laborContribution,
                composite = composite,
                opennessShare = opennessShare,
                laborShare = laborShare,
                laborMin = item.laborMin,
            )
        }
        // 排序：综合分降序；平分按编号字典序兜底，保证同输入结果稳定可复现。
        val sorted = entries.sortedWith(compareByDescending<WeightEntry> { it.composite }.thenBy { it.id })
        return WeightResult(scheme = scheme, entries = sorted, rejected = rejected)
    }

    /** 入参校验：返回拒收原因码；通过返回 WEIGHT_CODE_OK。 */
    private fun rejectReason(item: WeightItem): Int {
        if (!item.openness.isFinite() || !item.laborMin.isFinite()) return WEIGHT_CODE_NON_FINITE
        if (item.openness < OPENNESS_MIN || item.openness > OPENNESS_MAX) return WEIGHT_CODE_OPENNESS_OUT
        if (item.laborMin < LABOR_MIN_MIN || item.laborMin > LABOR_MAX_MIN) return WEIGHT_CODE_LABOR_OUT
        return WEIGHT_CODE_OK
    }

    /**
     * 取 TopK：K 夹紧到 [0, 条目数]；K ≤ 0 返回空表，K > 条目数返回全表。
     * 适用条件：result 来自同一 Host 的 rank 结果。
     */
    fun topK(result: WeightResult, k: Int): List<WeightEntry> {
        if (k <= 0) return emptyList()
        return result.entries.take(k)
    }

    /** 方案切换对照：同批数据跑两套方案，便于比较排序差。 */
    fun rankBothSchemes(items: List<WeightItem>): Map<WeightScheme, WeightResult> {
        return mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED),
            WeightScheme.OPENNESS_FIRST to rank(items, WeightScheme.OPENNESS_FIRST),
        )
    }

    /** 幂等校验：同批同方案两次排序结果编号序列一致。 */
    fun rankTwiceEqual(items: List<WeightItem>, scheme: WeightScheme): Boolean {
        return rank(items, scheme).entries.map { it.id } ==
            rank(items, scheme).entries.map { it.id }
    }

    /** 两方案名次差：按编号对齐，返回首位名次差的绝对值列表；编号缺失记 -1。 */
    fun rankPositionDelta(first: WeightResult, second: WeightResult): Map<String, Int> {
        val firstPos = first.entries.mapIndexed { index, entry -> entry.id to index }.toMap()
        return second.entries.mapIndexed { index, entry ->
            val base = firstPos[entry.id] ?: -1
            entry.id to if (base < 0) -1 else kotlin.math.abs(base - index)
        }.toMap()
    }

    /** 条目综合分是否落在理论区间：越界说明归一化或权重被改动，供自检拦截。 */
    fun inCompositeRange(entry: WeightEntry): Boolean {
        return entry.composite in COMPOSITE_MIN..COMPOSITE_MAX
    }

    /** 拒收条目按原因码分组：编号 → 原因码列表，便于统计主要拒收类型。 */
    fun rejectedByReason(result: WeightResult): Map<Int, List<String>> {
        return result.rejected.groupBy { it.reasonCode }
            .mapValues { (_, list) -> list.map { it.item.id } }
    }

    /** 批次平均综合分：空表回退 0.0；与 Stats 口径一致，Host 侧供快速对照。 */
    fun averageComposite(result: WeightResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.composite } / result.entries.size
    }

    /** 方案权重自检：权重和是否接近期望 1.0；偏差 1e-9 内视为闭合。 */
    fun schemeWeightBalanced(scheme: WeightScheme): Boolean {
        return kotlin.math.abs(weightSum(scheme) - WEIGHT_SUM_EXPECTED) <= 1e-9
    }
}
