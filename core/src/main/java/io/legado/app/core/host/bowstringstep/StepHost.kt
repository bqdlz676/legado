package io.legado.app.core.host.bowstringstep

/**
 * 射程分阶执行层（step 包）。
 * 纯函数、无平台依赖；非法输入返回 [StepTier.INVALID] 的确定对象，不抛异常。
 */
class StepHost {

    /**
     * 单条射程落阶。
     * 判定顺序：脏数 → 无穷 → 负射程 → 边界计数；先拦脏数是因为边界比较遇 NaN
     * 会全部落负，若先比边界会把 NaN 误判成近阶。
     */
    fun classify(rangeM: Double): StepResult {
        if (rangeM.isNaN()) {
            return StepResult(rangeM, StepTier.INVALID, false, "射程为 NaN，无法落阶")
        }
        if (rangeM.isInfinite()) {
            return StepResult(rangeM, StepTier.INVALID, false, "射程为无穷，超出器物注记区间")
        }
        if (rangeM < StepSpec.MIN_VALID_M) {
            return StepResult(rangeM, StepTier.INVALID, false, "射程为负，测距失真")
        }
        val boundaryHit = isBoundary(rangeM)
        val tier = resolveTier(rangeM)
        val reason = when (tier) {
            StepTier.INVALID -> "未落入五阶"
            else -> "射程 $rangeM 米，归入${tier.label}阶"
        }
        return StepResult(rangeM, tier, boundaryHit, reason)
    }

    /**
     * 批量落阶。顺序处理，保持输入次序，便于台账按原序复核。
     */
    fun classifyBatch(ranges: List<Double>): List<StepResult> {
        return ranges.map { classify(it) }
    }

    /**
     * 边界表导出：每条边界与其上一阶对应，供 UI 或台账绘制阶界刻度。
     */
    fun boundaries(): List<StepBoundary> {
        val upperTiers = listOf(StepTier.MID, StepTier.FAR, StepTier.EXTREME, StepTier.SUPER)
        return StepSpec.BOUNDARIES_M.zip(upperTiers) { bound, tier ->
            StepBoundary(bound, tier)
        }
    }

    /**
     * 阶区间导出：五阶各自的下界、上界与汉文注记，供台账画阶谱。
     */
    fun intervals(): List<StepInterval> {
        return StepTier.FIVE_TIERS.map { tier ->
            StepInterval(
                tier = tier,
                lowerBoundM = tier.lowerBoundM,
                upperBoundM = tier.upperBoundM,
                label = tier.label
            )
        }
    }

    /**
     * 是否恰好命中边界。容差取 [StepSpec.BOUNDARY_EPSILON]，吸收浮点末位误差；
     * 命中边界不改变「等值归上一阶」的归属，只是额外标记出来供边界复核。
     */
    fun isBoundary(rangeM: Double): Boolean {
        if (rangeM.isNaN() || rangeM.isInfinite()) return false
        return StepSpec.BOUNDARIES_M.any { bound ->
            Math.abs(rangeM - bound) <= StepSpec.BOUNDARY_EPSILON
        }
    }

    /**
     * 离当前射程最近的边界。非法输入返回 null；超阶方向上没有更高边界时，
     * 取最高一条边界作为最近参照，保证台账总能给出对照刻度。
     */
    fun nearestBoundary(rangeM: Double): StepBoundary? {
        if (rangeM.isNaN() || rangeM.isInfinite()) return null
        val table = boundaries()
        return table.minByOrNull { bound -> Math.abs(bound.upperBoundM - rangeM) }
    }

    /**
     * 到最近边界的距离（米）。非法射程记 0.0，避免在统计里混入 NaN 污染均值。
     */
    fun distanceToNearestBoundary(rangeM: Double): Double {
        val nearest = nearestBoundary(rangeM) ?: return 0.0
        return Math.abs(nearest.upperBoundM - rangeM)
    }

    /**
     * 两条射程是否跨阶。跨阶说明一次校射调整越过了阶界，台账需单独标注；
     * 任一为非法输入都视为未跨阶，避免无效记录触发跨阶告警。
     */
    fun crossesBoundary(fromM: Double, toM: Double): Boolean {
        val first = classify(fromM)
        val second = classify(toM)
        if (first.tier == StepTier.INVALID || second.tier == StepTier.INVALID) return false
        return first.tier != second.tier
    }

    /**
     * 落阶结果的汉文描述。区间按阶上下界填模板；无效阶只出兜底注记。
     */
    fun describe(result: StepResult): String {
        if (result.tier == StepTier.INVALID) return result.reason
        val tier = result.tier
        val upper = if (tier.upperBoundM.isInfinite()) "∞" else tier.upperBoundM.toString()
        return StepSpec.RANGE_DESC_TEMPLATE.format(tier.label, tier.lowerBoundM, upper)
    }

    /**
     * 阶序下标：近 0、中 1、远 2、极 3、超 4；INVALID 记 -1。
     * 下标用于排序与画阶谱，不替代阶名注记。
     */
    fun tierIndex(tier: StepTier): Int {
        return StepTier.FIVE_TIERS.indexOf(tier)
    }

    /**
     * 判断射程是否落在指定阶内。边界口径与落阶一致：左闭右开；
     * 非法射程对任何阶都返回 false，避免脏记录被误并入某阶统计。
     */
    fun inTier(rangeM: Double, tier: StepTier): Boolean {
        val result = classify(rangeM)
        return result.tier == tier
    }

    /**
     * 相邻条目跨阶次数。按输入次序两两比较，校射前后换阶才计入；
     * 非法条目参与比较时跳过该对，不把脏数据算成一次跨阶。
     */
    fun transitionCount(results: List<StepResult>): Int {
        var count = 0
        for (index in 1 until results.size) {
            val prev = results[index - 1]
            val curr = results[index]
            if (prev.tier == StepTier.INVALID || curr.tier == StepTier.INVALID) continue
            if (prev.tier != curr.tier) count += 1
        }
        return count
    }

    /**
     * 最远有效射程条目。无有效条目返回 null，由调用方判空，本层不造假最远记录。
     */
    fun longestShot(results: List<StepResult>): StepResult? {
        return results.filter { it.tier != StepTier.INVALID }.maxByOrNull { it.rangeM }
    }

    /**
     * 有效条目平均射程。分母只计有效条目；空台账记 0.0，不除零。
     */
    fun validAverageRange(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return 0.0
        return round3(valid.sumOf { it.rangeM } / valid.size)
    }

    /** 可落阶的五阶清单，供台账画阶谱时遍历，不重复硬编码阶名 */
    fun validTiers(): List<StepTier> = StepTier.FIVE_TIERS

    /** 边界条数：五阶之间有四条分界，导出供刻度校验 */
    fun boundaryCount(): Int = StepSpec.BOUNDARIES_M.size

    /**
     * 阶归属核心：数有几条边界不超过当前射程。
     * 用「≤」而非「<」，恰等边界计入上一阶，与写死口径一致；计数 0 为近阶，
     * 计数达到边界条数为超阶。
     */
    private fun resolveTier(rangeM: Double): StepTier {
        val crossed = StepSpec.BOUNDARIES_M.count { bound -> bound <= rangeM }
        return when (crossed) {
            0 -> StepTier.NEAR
            1 -> StepTier.MID
            2 -> StepTier.FAR
            3 -> StepTier.EXTREME
            else -> StepTier.SUPER
        }
    }

    /** 三位修约：射程注记保留到厘米量级，多写小数是噪声 */
    private fun round3(value: Double): Double {
        return Math.round(value * 1000.0) / 1000.0
    }
}
