package io.legado.app.core.host.meteorstep

/**
 * 亮度分阶宿主。
 * 口径：亮度标度归一到 [0,1]，切成暗/微/明/亮/耀五阶；
 * 等值归属写死为高阶——亮度恰好等于边界时归入上一阶，避免同一数值两阶摇摆。
 */
class MeteorStepHost(
    private val profile: MeteorStepProfile = defaultProfile()
) {

    /** 单值落阶；NaN/无穷返回 Unknown，越界值先夹取到 [0,1] 再判阶。 */
    fun classify(brightness: Double): MeteorStepState {
        if (!isFinite(brightness)) {
            return MeteorStepState.Unknown
        }
        val clamped = brightness.coerceIn(0.0, 1.0)
        val levelId = resolveLevelId(clamped)
        val level = levelAt(levelId, clamped)
        return MeteorStepState.Classified(level, brightness)
    }

    /** 批量落阶：逐个独立判定，保持入参顺序；非法值对应位置为 Unknown。 */
    fun classifyBatch(values: List<Double>): List<MeteorStepState> {
        return values.map { classify(it) }
    }

    /** 按阶位取区间描述，供边界自检与界面展示；id 越界时收敛到首末阶。 */
    fun levelBounds(id: Int): MeteorStepLevel {
        val safeId = id.coerceIn(0, profile.levelCount() - 1)
        return levelAt(safeId, 0.0)
    }

    /** 落阶细节：返回状态与命中的边界序号；-1 表示未跨任何边界即首阶，便于调试等值归属。 */
    fun classifyDetail(brightness: Double): Pair<MeteorStepState, Int> {
        if (!isFinite(brightness)) {
            return Pair(MeteorStepState.Unknown, -1)
        }
        val clamped = brightness.coerceIn(0.0, 1.0)
        val boundaries = sortedBoundaries()
        var levelId = 0
        var hit = -1
        for (index in boundaries.indices) {
            if (clamped >= boundaries[index]) {
                levelId += 1
                hit = index
            } else {
                break
            }
        }
        levelId = levelId.coerceIn(0, profile.levelCount() - 1)
        return Pair(MeteorStepState.Classified(levelAt(levelId, clamped), brightness), hit)
    }

    /** 剖面自检：边界条数齐套、无重复、升序且落在标度内；问题逐条记入报告。 */
    fun profileHealth(): MeteorStepProfileReport {
        val issues = mutableListOf<String>()
        val boundaries = profile.boundaries.filter { isFinite(it) }
        val expected = profile.levelCount() - 1
        if (boundaries.size != expected) {
            issues.add("边界条数 ${boundaries.size} 不等于阶数减一 $expected")
        }
        val duplicated = boundaries.groupBy { it }.filter { it.value.size > 1 }.keys
        if (duplicated.isNotEmpty()) {
            issues.add("存在重复边界 $duplicated")
        }
        for (index in 1 until boundaries.size) {
            if (boundaries[index] < boundaries[index - 1]) {
                issues.add("边界非升序：${boundaries[index - 1]} 大于 ${boundaries[index]}")
            }
        }
        val outOfRange = boundaries.filter { it < 0.0 || it > 1.0 }
        if (outOfRange.isNotEmpty()) {
            issues.add("边界超出 [0,1] 标度")
        }
        return MeteorStepProfileReport(
            valid = issues.isEmpty(),
            levelCount = profile.levelCount(),
            issueCount = issues.size,
            issues = issues
        )
    }

    /** 逐阶数值带：首阶下界零，末阶上界一，带宽即上下界之差。 */
    fun describeBands(): List<MeteorStepBand> {
        val bands = mutableListOf<MeteorStepBand>()
        for (id in 0 until profile.levelCount()) {
            val level = levelAt(id, 0.0)
            bands.add(
                MeteorStepBand(
                    levelId = id,
                    lowerBound = level.lowerBound,
                    upperBound = level.upperBound,
                    width = level.upperBound - level.lowerBound
                )
            )
        }
        return bands
    }

    /** 单阶带宽；id 越界收敛到首末阶后取值，避免外部直接读边界数组。 */
    fun bandWidth(id: Int): Double {
        val safeId = id.coerceIn(0, profile.levelCount() - 1)
        val level = levelAt(safeId, 0.0)
        return level.upperBound - level.lowerBound
    }

    /** 阶位中点亮度：返回该阶带内中点，供标尺刻度与测试边界复核。 */
    fun bandMidpoint(id: Int): Double {
        val level = levelBounds(id)
        return (level.lowerBound + level.upperBound) / 2.0
    }

    /** 阶位判定：逐条边界向上比，命中几条边界就落在第几阶；>= 保证等值归高阶。 */
    private fun resolveLevelId(brightness: Double): Int {
        var levelId = 0
        for (boundary in sortedBoundaries()) {
            if (brightness >= boundary) {
                levelId += 1
            } else {
                break
            }
        }
        return levelId.coerceIn(0, profile.levelCount() - 1)
    }

    /** 取边界的升序副本：外部传入乱序边界时不污染原剖面，判定仍按升序走。 */
    private fun sortedBoundaries(): List<Double> {
        return profile.boundaries.filter { isFinite(it) }.sorted()
    }

    /** 组装阶位区间；末阶上界收为 1.0，首阶下界收为 0.0。 */
    private fun levelAt(id: Int, brightness: Double): MeteorStepLevel {
        val boundaries = sortedBoundaries()
        val lower = if (id == 0) 0.0 else boundaries[id - 1]
        val upper = if (id >= boundaries.size) 1.0 else boundaries[id]
        val label = profile.labels.getOrElse(id) { "未命名" }
        return MeteorStepLevel(id = id, label = label, lowerBound = lower, upperBound = upper)
    }

    private fun isFinite(x: Double): Boolean = !x.isNaN() && !x.isInfinite()

    companion object {
        /** 默认边界：0.15 / 0.35 / 0.60 / 0.85，覆盖暗到耀整段标度。 */
        fun defaultProfile(): MeteorStepProfile = MeteorStepProfile(
            boundaries = listOf(0.15, 0.35, 0.60, 0.85),
            labels = listOf("暗", "微", "明", "亮", "耀")
        )
    }
}
