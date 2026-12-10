package io.legado.app.core.host.noonstep

/** 一日分钟数（24 × 60）：Host 落段校验与 Stats 带时长推算共用同一口径。 */
const val DAY_MINUTES = 1440

/**
 * 一日光段标签；夜段在晨前与暮后重复出现，共用 NIGHT 标签。
 */
enum class SolarSegment {
    NIGHT,          // 高度角低于 -6°
    DAWN_TWILIGHT,  // 晨蒙影：-6° ≤ 高度角 < 0°
    DAY,            // 昼段：高度角 ≥ 0°
    DUSK_TWILIGHT   // 暮蒙影：数值判据与晨蒙相同，按所处时间位置区分标签
}

/**
 * 分段采样点；minute 为 0..1439 的分钟数，altitude 为高度角。
 */
data class SolarStepSample(val minute: Int, val altitude: Double)

/**
 * 段边界分钟数；某一侧无对应样本时记 -1，便于上层区分“无界”与“第 0 分钟”。
 */
data class SolarStepBoundary(
    val dawnTwilightStart: Int,
    val dayStart: Int,
    val dayEnd: Int,
    val duskTwilightEnd: Int
)

/**
 * 单个采样点落段结果。
 */
data class SolarStepPoint(val minute: Int, val altitude: Double, val segment: SolarSegment)

/**
 * 一日时间带：一段连续区间及其时长。
 * startMinute 与 endMinute 为闭开区间端点；durationMinutes 为端点差，缺失段记 0。
 */
data class SolarBand(
    val segment: SolarSegment,
    val startMinute: Int,
    val endMinute: Int,
    val durationMinutes: Int
)

/**
 * 入参校验结果；valid 为 false 时 reason 说明首个命中的问题。
 */
data class StepValidation(val valid: Boolean, val reason: String)

/**
 * 分段方案：边界 + 逐样本落段结果；sourceSampleCount 记录入样条数。
 */
data class SolarStepPlan(
    val boundary: SolarStepBoundary,
    val points: List<SolarStepPoint>,
    val sourceSampleCount: Int,
    val validation: StepValidation
)

/** 采样质量评级；按样本数与缺口数逐级判定，供上层决定是否补采。 */
enum class StepQuality { GOOD, SPARSE, GAPPED, EMPTY }

/**
 * 覆盖度统计：采样点数、已覆盖跨度、缺口条数与质量评级。
 * 缺口指相邻样本分钟差超过阈值的间隔，阈值在 Host 中登记。
 */
data class StepCoverage(
    val sampledMinutes: Int,
    val coveredSpan: Int,
    val gapCount: Int,
    val quality: StepQuality
)

/** 窗口内多数落段结果；窗口无样本时记 NIGHT 兜底，样本数为 0。 */
data class WindowMajority(val segment: SolarSegment, val sampleCount: Int)

/** 边界完整性检查：四段边界是否齐备，complete 为四项同时具备。 */
data class StepBoundaryCheck(
    val hasDawn: Boolean,
    val hasDay: Boolean,
    val hasDusk: Boolean,
    val complete: Boolean
)
