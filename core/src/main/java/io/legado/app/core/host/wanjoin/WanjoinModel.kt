package io.legado.app.core.host.wanjoin

/**
 * 万字不到头纹转角接续模型：相邻单元偏转角（整数度）与边长推接续状态、是否错缝与建议角，纯 JVM 纯整数。
 *
 * 为什么角度取整数度：万字纹走正折角，邻角差只按整型度数比对，容差 2 度内视为顺接，不做浮点夹角。
 */

/** 接续归因：READY 邻角顺接；STAGGERED 邻角错缝；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class JoinReason {
    READY,
    STAGGERED,
    SIDE_ZERO,
    INVALID,
}

/**
 * 接续结论（全部整数，禁 null 兜底）。
 *
 * @property reason 接续归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常邻接成纹。
 * @property prevAngle 前一单元偏转角（入参原值，0–359）。
 * @property angle 当前单元偏转角（入参原值，0–359）。
 * @property side 单元边长（入参原值）。
 * @property diff 邻角差 = abs(angle - prevAngle)。
 * @property joined 是否顺接（差 ≤2 且边长 >0）。
 * @property staggered 是否错缝（差 >2）。
 * @property suggestedAngle 建议角：错缝时回邻角对齐，否则归正到最近 90° 折角。
 */
data class JoinResolution(
    val reason: JoinReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val prevAngle: Int,
    val angle: Int,
    val side: Int,
    val diff: Int,
    val joined: Boolean,
    val staggered: Boolean,
    val suggestedAngle: Int,
)

/** 事件封闭集合：壳层发动作，接续规则收口在 [WanjoinHost]。 */
sealed interface JoinEvent {

    /** 按邻角、当前角、边长接续；越界或负值落 Failed，边长为零落 Empty，错缝落 Degraded。 */
    data class Inspect(
        val prevAngle: Int,
        val angle: Int,
        val side: Int,
        val nowMs: Long,
    ) : JoinEvent

    /** 复位：清空接续结论（累计统计不清零）。 */
    data object Reset : JoinEvent
}

/** 收口标记：READY 顺接；STAGGERED 错缝；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class JoinMark {
    READY,
    STAGGERED,
    SIDE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 顺接；Degraded 错缝；Empty 边长为零；Failed 入参非法。 */
sealed interface JoinStage {

    data object Ready : JoinStage

    data object Degraded : JoinStage

    data object Empty : JoinStage

    data object Failed : JoinStage
}
