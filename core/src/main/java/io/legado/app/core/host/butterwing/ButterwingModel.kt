package io.legado.app.core.host.butterwing

/**
 * 蝶翼压印包：翼展与对称性测算，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 左右翼对称性测算结果（全部整数，禁 null 兜底）。
 *
 * @property leftWidth 左翼宽（入参原值）。
 * @property rightWidth 右翼宽（入参原值）。
 * @property widthDiff 左右翼宽差（取整数绝对差）。
 * @property totalWidth 总翼宽（左翼宽 + 右翼宽）。
 * @property needMirrorFix 是否需镜像修正（宽差 > 容差 1）。
 * @property advisedMirror 建议是否执行镜像修版（与需修正同口径）。
 */
data class WingResult(
    val leftWidth: Int,
    val rightWidth: Int,
    val widthDiff: Int,
    val totalWidth: Int,
    val needMirrorFix: Boolean,
    val advisedMirror: Boolean,
)

/** 事件封闭集合：壳层发动作，对称判定规则收口在 [ButterwingHost]。 */
sealed interface WingEvent {

    /** 按左右翼宽测算；负值落 Failed，两翼皆零落 Empty。 */
    data class Measure(
        val leftWidth: Int,
        val rightWidth: Int,
        val nowMs: Long,
    ) : WingEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WingEvent
}

/** 收口标记：READY 对称合规；MIRROR 宽差超容差待修版；WING_ZERO 两翼皆零；INVALID 入参非法。 */
enum class WingMark {
    READY,
    MIRROR,
    WING_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 对称合规；Degraded 宽差超容差待镜像；Empty 两翼皆零；Failed 入参非法。 */
sealed interface WingStage {

    data object Ready : WingStage

    data object Degraded : WingStage

    data object Empty : WingStage

    data object Failed : WingStage
}
