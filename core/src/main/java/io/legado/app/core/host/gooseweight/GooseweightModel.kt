package io.legado.app.core.host.gooseweight

/**
 * 雁阵纹压印·压深纸厚包：压深与纸厚推算凸高，判断是否压穿（压深 > 纸厚五分之三），给出建议压深。
 *
 * 纯 JVM 纯整数，本包独立声明，不引用其他宿主包；时间由 nowMs 入参携带，不读系统时钟。
 */

/**
 * 压印测算结果（全部整数，禁 null 兜底）。
 *
 * @property pressDepth 入参压深原值。
 * @property paperThickness 入参纸厚原值。
 * @property convexHeight 背面凸高 = 压深 × 2 / 3（整数商）。
 * @property pierced 是否压穿：压深严格大于纸厚之五分之三。
 * @property thresholdDepth 压穿临界深度 = 纸厚 × 3 / 5。
 * @property suggestedPressDepth 建议压深：压穿时取临界深度（至少一像素），否则沿用原压深。
 */
data class WeightResult(
    val pressDepth: Int,
    val paperThickness: Int,
    val convexHeight: Int,
    val pierced: Boolean,
    val thresholdDepth: Int,
    val suggestedPressDepth: Int,
)

/** 事件封闭集合：壳层发动作，压印规则收口在 [GooseweightHost]。 */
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

/** 收口标记：READY 压深合规；PIERCE 压穿纸面；PAPER_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    PIERCE,
    PAPER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 压深合规；Degraded 压穿纸面；Empty 纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
