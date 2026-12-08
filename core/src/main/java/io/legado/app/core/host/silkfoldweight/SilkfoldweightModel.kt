package io.legado.app.core.host.silkfoldweight

// 双权重排序注记：把一批扇品按扇面面积与工时两套权重折算成可比得分，
// 输出 TopK 与每条的面积段、工时段贡献分解。
// 适用条件：只做批次内相对排序，得分是批次内归一化值，不跨批次比较。

/** 默认 TopK：未指定条数时取前十，避免一次摊开全表。 */
const val SILK_DEFAULT_TOP_K = 10

/** 均衡方案面积权重：面积与工时各占一半。 */
const val SILK_BALANCED_AREA_WEIGHT = 0.5

/** 均衡方案工时权重：与面积权重互补，和为 1。 */
const val SILK_BALANCED_HOUR_WEIGHT = 0.5

/** 面积优先方案面积权重：料面分量占七成。 */
const val SILK_AREA_FIRST_AREA_WEIGHT = 0.7

/** 面积优先方案工时权重：工时分量占三成，与面积权重互补。 */
const val SILK_AREA_FIRST_HOUR_WEIGHT = 0.3

/**
 * 权重方案：均衡看重工料相抵，面积优先看重扇面分量。
 * 两套权重和都为 1，保证得分上限落在归一化区间内。
 */
enum class WeightScheme(
    val areaWeight: Double,
    val hourWeight: Double,
    val label: String,
) {
    BALANCED(SILK_BALANCED_AREA_WEIGHT, SILK_BALANCED_HOUR_WEIGHT, "均衡"),
    AREA_FIRST(SILK_AREA_FIRST_AREA_WEIGHT, SILK_AREA_FIRST_HOUR_WEIGHT, "面积优先");

    /** 方案键名：落账与切换时用稳定字符串，不枚举中文直存。 */
    val code: String
        get() = when (this) {
            BALANCED -> "balanced"
            AREA_FIRST -> "area_first"
        }
}

/** 扇品条目：编号、扇面面积（平方毫米）、工时（小时）。 */
data class SilkfoldItem(
    val id: String,
    val areaSqMm: Double,
    val workHours: Double,
) {
    /** 面积是否可参与归一：非有限或非正的面积按零料处理。 */
    val usableArea: Boolean
        get() = areaSqMm.isFinite() && areaSqMm > 0.0

    /** 工时是否可参与归一：非有限或非正的工时按零工处理。 */
    val usableHours: Boolean
        get() = workHours.isFinite() && workHours > 0.0
}

/**
 * 排序结果条目：排名、得分、两项归一值与贡献占比。
 * areaShare 为面积段占得分的比例，hourShare 为工时段占比，二者和为 1（得分非零时）。
 */
data class SilkfoldRanked(
    val rank: Int,
    val item: SilkfoldItem,
    val score: Double,
    val areaNorm: Double,
    val hourNorm: Double,
    val areaShare: Double,
    val hourShare: Double,
    val schemeCode: String,
) {
    /** 得分是否为零：零分时贡献占比不做除法，避免除零。 */
    val scoreIsZero: Boolean
        get() = score == SILK_SCORE_FLOOR
}

/** 批次排序汇总：TopK 清单与全量得分分布，供榜单与对照两用。 */
data class SilkfoldBoard(
    val schemeCode: String,
    val total: Int,
    val top: List<SilkfoldRanked>,
    val all: List<SilkfoldRanked>,
) {
    /** 榜单是否为空：空批次回空清单，不返回 null。 */
    val empty: Boolean
        get() = all.isEmpty()
}

/** 得分下限：归一加权后得分不低于 0，低于此值按零分处理。 */
const val SILK_SCORE_FLOOR = 0.0

/** 高分档得分下限：归一得分不低于此值归入高分档。 */
const val SILK_SCORE_HIGH_RATIO = 0.7

/** 中分档得分下限：归一得分不低于此值归入中分档，其余为低分档。 */
const val SILK_SCORE_MID_RATIO = 0.4

/** 面积段主导阈值：面积占比不低于此值记为料面主导。 */
const val SILK_AREA_DOMINANT_RATIO = 0.5

/**
 * 得分分解：保留两项归一值、两段绝对分量与总分，
 * 便于逐条复盘得分来自面积还是工时，不靠占比反推。
 */
data class ScoreBreakdown(
    val item: SilkfoldItem,
    val areaNorm: Double,
    val hourNorm: Double,
    val areaPart: Double,
    val hourPart: Double,
    val score: Double,
) {
    /** 分量是否齐全：两段分量都非负，总分等于两段之和。 */
    val balanced: Boolean
        get() = areaPart >= 0.0 && hourPart >= 0.0 &&
            Math.abs(score - (areaPart + hourPart)) <= 1e-9
}

/** 名次挪动记录：两套方案对照时记录编号、原名次、新名次与挪动差值。 */
data class RankMovement(
    val id: String,
    val fromRank: Int,
    val toRank: Int,
    val delta: Int,
) {
    /** 名次是否上升：新名次数字变小为上升。 */
    val movedUp: Boolean
        get() = toRank < fromRank

    /** 挪动绝对值：排对照清单时按此看变化大小。 */
    val absDelta: Int
        get() = Math.abs(delta)
}
