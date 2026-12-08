package io.legado.app.core.host.zhushablank

/**
 * 空样本兜底 · 宿主状态机。
 * 职责：分类输入 → 按类别给固定回退指标 → 产出字段齐全的快照；
 * 全程不抛异常、不返回 null，六种病态输入各有确定出口。
 */

/** 兜底级别：标记回退是缺样本、几何失效还是极端浓淡，便于界面分级提示。 */
enum class FallbackLevel {
    /** 未走兜底。 */
    NONE,
    /** 样本缺失：空列表或全 NaN。 */
    SAMPLE,
    /** 几何失效：半径 0 或单滴。 */
    GEOMETRY,
    /** 极端浓淡：封顶或托底。 */
    EXTREME
}

/** 兜底结果包装：类别码与快照同出。 */
data class BlankResult(
    val code: BlankErrorCode,
    val kind: BlankKind,
    val stats: BlankSampleStats
)

class BlankSampleHost {

    /** 最近一次快照；初始为空态快照，保证 currentStats() 任何时刻有确定返回。 */
    private var snapshot: BlankSampleStats = BlankSampleStats.empty()

    /**
     * 主入口：解析一帧输入。
     * 分类后逐类别填指标：病态类别走回退值，正常类别做归一化透传。
     */
    fun resolve(input: BlankInput): BlankResult {
        val kind = input.classify()
        val coverage = input.sampleCoverage()
        val stats = when (kind) {
            BlankKind.EMPTY -> emptySnapshot(coverage)
            BlankKind.ALL_NAN -> allNaNSnapshot(coverage)
            BlankKind.ZERO_RADIUS -> zeroRadiusSnapshot(input, coverage)
            BlankKind.SINGLE_DROP -> singleDropSnapshot(input, coverage)
            BlankKind.SUPER_THICK -> superThickSnapshot(input, coverage)
            BlankKind.SUPER_THIN -> superThinSnapshot(input, coverage)
            BlankKind.NORMAL -> normalSnapshot(input, coverage)
            BlankKind.UNKNOWN_KIND -> emptySnapshot(coverage).copy(kind = BlankKind.UNKNOWN_KIND)
        }
        snapshot = stats
        val code = if (kind == BlankKind.UNKNOWN_KIND) BlankErrorCode.UNKNOWN_KIND else BlankErrorCode.OK
        return BlankResult(code, kind, stats)
    }

    /** 空样本：全部指标归零，标注空态；不读任何样本值。 */
    private fun emptySnapshot(coverage: Double): BlankSampleStats = BlankSampleStats(
        kind = BlankKind.EMPTY,
        valid = false,
        fallback = true,
        fallbackLevel = FallbackLevel.SAMPLE,
        radius = 0.0,
        opacity = 0.0,
        concentration = 0.0,
        centerConcentration = 0.0,
        edgeSharpness = 0.0,
        haloRadius = 0.0,
        validSampleCount = 0,
        coverage = coverage,
        reasonCode = "EMPTY",
        message = BlankKind.EMPTY.label()
    )

    /** 全 NaN：有效样本数 0，指标归零；与空样本分开标注便于定位脏数据。 */
    private fun allNaNSnapshot(coverage: Double): BlankSampleStats = BlankSampleStats(
        kind = BlankKind.ALL_NAN,
        valid = false,
        fallback = true,
        fallbackLevel = FallbackLevel.SAMPLE,
        radius = 0.0,
        opacity = 0.0,
        concentration = 0.0,
        centerConcentration = 0.0,
        edgeSharpness = 0.0,
        haloRadius = 0.0,
        validSampleCount = 0,
        coverage = coverage,
        reasonCode = "ALL_NAN",
        message = BlankKind.ALL_NAN.label()
    )

    /** 半径 0：保留不透明度与浓度，外晕与锐度归零；中心浓度按输入浓度兜底。 */
    private fun zeroRadiusSnapshot(input: BlankInput, coverage: Double): BlankSampleStats = BlankSampleStats(
        kind = BlankKind.ZERO_RADIUS,
        valid = false,
        fallback = true,
        fallbackLevel = FallbackLevel.GEOMETRY,
        radius = 0.0,
        opacity = clamp01(input.opacity),
        concentration = clamp01(input.concentration),
        centerConcentration = clamp01(input.concentration),
        edgeSharpness = 0.0,
        haloRadius = 0.0,
        validSampleCount = input.validSampleCount(),
        coverage = coverage,
        reasonCode = "ZERO_RADIUS",
        message = BlankKind.ZERO_RADIUS.label()
    )

    /** 单滴：中心浓度取首个有效样本；内外环重合，锐度为 0；外晕按半径与不透明度估。 */
    private fun singleDropSnapshot(input: BlankInput, coverage: Double): BlankSampleStats {
        val drop = input.firstValid() ?: 0.0
        val halo = input.radius * (1.0 - clamp01(input.opacity)) * HALO_GAIN
        return BlankSampleStats(
            kind = BlankKind.SINGLE_DROP,
            valid = false,
            fallback = true,
            fallbackLevel = FallbackLevel.GEOMETRY,
            radius = input.radius,
            opacity = clamp01(input.opacity),
            concentration = clamp01(input.concentration),
            centerConcentration = clamp01(drop),
            edgeSharpness = 0.0,
            haloRadius = halo,
            validSampleCount = 1,
            coverage = coverage,
            reasonCode = "SINGLE_DROP",
            message = BlankKind.SINGLE_DROP.label()
        )
    }

    /** 极浓：浓度封顶 1，中心浓度同步封顶；其余指标按输入归一透传。 */
    private fun superThickSnapshot(input: BlankInput, coverage: Double): BlankSampleStats {
        val capped = Math.min(1.0, input.concentration)
        return BlankSampleStats(
            kind = BlankKind.SUPER_THICK,
            valid = true,
            fallback = true,
            fallbackLevel = FallbackLevel.EXTREME,
            radius = input.radius,
            opacity = clamp01(input.opacity),
            concentration = capped,
            centerConcentration = capped,
            edgeSharpness = 1.0,
            haloRadius = 0.0,
            validSampleCount = input.validSampleCount(),
            coverage = coverage,
            reasonCode = "SUPER_THICK",
            message = BlankKind.SUPER_THICK.label()
        )
    }

    /** 极淡：浓度托底 0，中心浓度托底；锐度按 0 记，外晕放宽。 */
    private fun superThinSnapshot(input: BlankInput, coverage: Double): BlankSampleStats {
        val floored = Math.max(0.0, input.concentration)
        val halo = input.radius * (1.0 - clamp01(input.opacity)) * HALO_GAIN
        return BlankSampleStats(
            kind = BlankKind.SUPER_THIN,
            valid = true,
            fallback = true,
            fallbackLevel = FallbackLevel.EXTREME,
            radius = input.radius,
            opacity = clamp01(input.opacity),
            concentration = floored,
            centerConcentration = floored,
            edgeSharpness = 0.0,
            haloRadius = halo,
            validSampleCount = input.validSampleCount(),
            coverage = coverage,
            reasonCode = "SUPER_THIN",
            message = BlankKind.SUPER_THIN.label()
        )
    }

    /** 正常：字段归一化透传，中心浓度取有效样本均值，锐度与外晕给保守估计。 */
    private fun normalSnapshot(input: BlankInput, coverage: Double): BlankSampleStats {
        val mean = meanValid(input)
        val opacity = clamp01(input.opacity)
        val halo = input.radius * (1.0 - opacity) * HALO_GAIN
        return BlankSampleStats(
            kind = BlankKind.NORMAL,
            valid = true,
            fallback = false,
            fallbackLevel = FallbackLevel.NONE,
            radius = input.radius,
            opacity = opacity,
            concentration = clamp01(input.concentration),
            centerConcentration = clamp01(mean * opacity),
            edgeSharpness = 0.5,
            haloRadius = halo,
            validSampleCount = input.validSampleCount(),
            coverage = coverage,
            reasonCode = "NORMAL",
            message = BlankKind.NORMAL.label()
        )
    }

    /** 有效样本均值：无有效样本返回 0，避免除零。 */
    private fun meanValid(input: BlankInput): Double {
        val valid = input.samples.filter { !it.isNaN() }
        if (valid.isEmpty()) return 0.0
        var sum = 0.0
        for (v in valid) sum += v
        return sum / valid.size
    }

    /** 钳到 [0,1]：NaN 退 0，越界值不允许流出兜底层。 */
    private fun clamp01(v: Double): Double {
        if (v.isNaN()) return 0.0
        if (v < 0.0) return 0.0
        if (v > 1.0) return 1.0
        return v
    }

    /** 只读快照：外部只能取当前快照引用。 */
    fun currentStats(): BlankSampleStats = snapshot

    companion object {
        /** 晕散系数：与采样环口径一致的经验倍率。 */
        private const val HALO_GAIN = 1.35
    }
}
