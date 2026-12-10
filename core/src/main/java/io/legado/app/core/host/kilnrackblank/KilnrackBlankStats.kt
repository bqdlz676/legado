package io.legado.app.core.host.kilnrackblank

/**
 * 空态兜底批次统计：按错误码计数，区分正常件与兜底件，并汇总装烧负荷。
 * 设计约束：空列表返回全零确定对象；统计口径复用 Host 解析结果，不另判分支。
 */

/**
 * 批次统计结果。
 * @param total 入参总条数；@param resolved 正常件（code=0）条数；@param fallback 兜底件（code 非零）条数。
 * @param byCode 错误码到条数；@param totalTierLoad 全部件装烧负荷之和。
 * @param avgTierLoad 平均单件负荷；@param fallbackRate 兜底件占总条数之比。
 * @param byLabel 错误码中文标签到条数；便于直接出注记，不依赖 Host 标签表二次拼接。
 */
data class RackBlankStats(
    val total: Int,
    val resolved: Int,
    val fallback: Int,
    val byCode: Map<Int, Int>,
    val totalTierLoad: Double,
    val avgTierLoad: Double,
    val fallbackRate: Double,
    val byLabel: Map<String, Int>
)

/**
 * 统计计算器：无状态，逐条复用 Host 解析。
 */
class KilnrackBlankStatsCalculator {

    private val host = KilnrackBlankHost()

    /**
     * 汇总入口：解析后按 code 分拣，负荷累加。
     * 为什么不在统计层重复钳制：兜底规则只在 Host 维护一处，统计只做聚合，避免规则分叉。
     */
    fun summarize(inputs: List<RackBlankInput>): RackBlankStats {
        // 空态兜底：总条数零、各计数零、负荷零、两张表为空。
        if (inputs.isEmpty()) {
            return RackBlankStats(0, 0, 0, emptyMap(), 0.0, 0.0, 0.0, emptyMap())
        }

        var resolvedCount = 0
        var fallbackCount = 0
        var loadSum = 0.0
        val byCode = mutableMapOf<Int, Int>()
        val byLabel = mutableMapOf<String, Int>()

        for (input in inputs) {
            val result = host.resolve(input)
            // 按 code 累加计数；标签表同步入账，标签口径来自 Host。
            byCode[result.code] = byCode.getOrDefault(result.code, 0) + 1
            val label = host.codeLabel(result.code)
            byLabel[label] = byLabel.getOrDefault(label, 0) + 1
            loadSum += result.tierLoad
            if (result.code == RackCode.OK) {
                resolvedCount += 1
            } else {
                fallbackCount += 1
            }
        }

        // 均值与兜底率以总条数为分母；空批已提前兜底，这里不再除零。
        val avgLoad = loadSum / inputs.size
        val fallbackRate = fallbackCount.toDouble() / inputs.size

        return RackBlankStats(
            total = inputs.size,
            resolved = resolvedCount,
            fallback = fallbackCount,
            byCode = byCode,
            totalTierLoad = loadSum,
            avgTierLoad = avgLoad,
            fallbackRate = fallbackRate,
            byLabel = byLabel
        )
    }

    /**
     * 取指定错误码的条数；无记录返回零。
     * 适用条件：外部回查某类边界输入在批次中的占比基数。
     */
    fun countOf(stats: RackBlankStats, code: Int): Int {
        return stats.byCode[code] ?: 0
    }

    /** 正常率：正常件占总条数之比，与兜底率互补。 */
    fun resolvedRate(stats: RackBlankStats): Double {
        return if (stats.total > 0) stats.resolved.toDouble() / stats.total else 0.0
    }

    /** 空匣钵件数；批次中占比过高提示入参采集缺尺寸。 */
    fun emptyCount(stats: RackBlankStats): Int {
        return countOf(stats, RackCode.EMPTY_ZERO)
    }

    /** 兜底件标签去重列表：按 code 表顺序排列，便于一次览尽本批出现过的边界类型。 */
    fun fallbackLabels(stats: RackBlankStats): List<String> {
        return stats.byCode.keys.sorted().map { host.codeLabel(it) }
    }

    /** 指定类别件数：类别口径与 Host.fallbackCategory 一致；无记录返回零。 */
    fun countByCategory(stats: RackBlankStats, category: String): Int {
        val codes = categoryCodes[category] ?: return 0
        return codes.sumOf { stats.byCode[it] ?: 0 }
    }

    /** 类别到错误码集合：与 Host.fallbackCategory 的分组一一对应。 */
    private val categoryCodes: Map<String, Set<Int>> = mapOf(
        "正常" to setOf(RackCode.OK),
        "空态" to setOf(RackCode.EMPTY_ZERO),
        "钳制" to setOf(RackCode.CLAMP_HUGE, RackCode.CLAMP_TINY, RackCode.NEG_TIER),
        "告警" to setOf(RackCode.ZERO_WALL, RackCode.ALL_NAN)
    )
}
