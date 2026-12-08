package io.legado.app.core.host.narcissusweight

/**
 * 水仙纹压印·压深纸厚模型：压深与纸厚推凸高、是否压穿（压深 > 纸厚五分之三）与建议压深，纯 JVM 纯整数。
 *
 * 为什么压穿阈值取 3/5：纸厚五分之三为承印安全线，超过即背面渗墨、纹样穿纸。
 */

/** 压印归因：READY 压深合规；PIERCED 压穿纸面；THICKNESS_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    PIERCED,
    THICKNESS_ZERO,
    INVALID,
}

/**
 * 压印测算结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压印归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常压印水仙纹。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 背面凸高 = 压深 × 2 / 3（整数商）。
 * @property pierced 是否压穿：压深严格大于安全临界深度。
 * @property thresholdDepth 安全临界深度 = 纸厚 × 3 / 5。
 * @property suggestedDepth 建议压深：压穿时取临界深度（下限一像素），否则沿用原压深。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val pierced: Boolean,
    val thresholdDepth: Int,
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压印规则收口在 [NarcissusweightHost]。 */
sealed interface WeightEvent {

    /** 按压深与纸厚测算；任一为负落 Failed，纸厚为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空测算结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 合规；PIERCED 压穿；THICKNESS_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    PIERCED,
    THICKNESS_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 压深合规；Degraded 压穿纸面；Empty 纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
