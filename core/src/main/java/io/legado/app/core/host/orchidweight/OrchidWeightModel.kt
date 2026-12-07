package io.legado.app.core.host.orchidweight

/**
 * 兰叶压深包：压深与纸厚推算凸高与压穿判定，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 压深测算结果（全部整数，禁 null 兜底）。
 *
 * @property pressDepth 压深（入参原值）。
 * @property paperThick 纸厚（入参原值）。
 * @property raisedHeight 凸高余量（纸厚 − 压深，整数差）。
 * @property pierce 是否压穿（压深 > 纸厚 × 3/5，等于边界不穿）。
 * @property advisedDepth 建议压深（纸厚 × 3/5，整数商）。
 */
data class WeightResult(
    val pressDepth: Int,
    val paperThick: Int,
    val raisedHeight: Int,
    val pierce: Boolean,
    val advisedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [OrchidWeightHost]。 */
sealed interface WeightEvent {

    /** 按压深与纸厚测算；负值落 Failed，压深或纸厚为 0 落 Empty。 */
    data class Measure(
        val pressDepth: Int,
        val paperThick: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 未压穿；PIERCE 压穿待减深；DEPTH_ZERO 压深为零；THICK_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    PIERCE,
    DEPTH_ZERO,
    THICK_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 压深合规；Degraded 压穿纸背；Empty 压深或纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
