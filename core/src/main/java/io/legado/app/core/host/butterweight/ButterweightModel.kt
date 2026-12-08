package io.legado.app.core.host.butterweight

/**
 * 蝶纹压印包：压深与纸厚推算凸高、判定是否压穿，纯 JVM 纯整数，本包独立声明，不引用其他宿主包。
 */

/**
 * 压印深度测算结果（全部整数，禁 null 兜底）。
 *
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 凸高（纸厚 - 压深，整数差）。
 * @property pressedThrough 是否压穿（压深 > 纸厚的 3/5）。
 * @property advisedDepth 建议压深（压穿时取纸厚 3/5，否则回写原压深）。
 */
data class WeightResult(
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val pressedThrough: Boolean,
    val advisedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压印规则收口在 [ButterweightHost]。 */
sealed interface WeightEvent {

    /** 按压深与纸厚测算；负值落 Failed，纸厚为 0 落 Empty，压深超纸厚落 Failed。 */
    data class Measure(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 压深合规；THROUGH 超过 3/5 待减压；THICK_ZERO 纸厚为零；OVER_PRESS 压深超纸厚；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    THROUGH,
    THICK_ZERO,
    OVER_PRESS,
    INVALID,
}

/** 宿主显式四态：Ready 压深合规；Degraded 已压穿待减压；Empty 纸厚为零；Failed 入参非法或压破纸面。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
