package io.legado.app.core.host.peonyweight

/**
 * 牡丹纹压印·压深纸厚包：压深与纸厚（整数像素）推算背面凸高、是否压穿，给出建议压深。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 压深纸厚结果（全部整数，禁 null 兜底）。
 *
 * @property pressDepth 入参压深原值（整数像素）。
 * @property paperThickness 入参纸厚原值（整数像素）。
 * @property convexHeight 背面凸高 = 压深 × 3 / 4（整数像素商）。
 * @property pierced 是否压穿（压深严格大于纸厚 × 3 / 5）。
 * @property thresholdDepth 压穿临界深度 = 纸厚 × 3 / 5（整数像素商）。
 * @property suggestedPressDepth 建议压深；压穿时取临界深度并保底一像素，未压穿沿用原压深。
 */
data class WeightResult(
    val pressDepth: Int,
    val paperThickness: Int,
    val convexHeight: Int,
    val pierced: Boolean,
    val thresholdDepth: Int,
    val suggestedPressDepth: Int,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [PeonyweightHost]。 */
sealed interface WeightEvent {

    /** 按压深与纸厚测算；任一为负落 Failed，纸厚为零落 Empty。 */
    data class Press(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 未压穿；PIERCE 已压穿；PAPER_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    PIERCE,
    PAPER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 未压穿；Degraded 已压穿；Empty 纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
