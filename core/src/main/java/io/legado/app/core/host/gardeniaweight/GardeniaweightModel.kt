package io.legado.app.core.host.gardeniaweight

/**
 * 栀子纹压印压深模型：压深与纸厚推凸高、是否压穿与建议压深，纯 JVM 纯整数。
 *
 * 为什么用整数余量：凸高 = 纸厚 - 压深，压穿阈值取纸厚 ×3/5，整值比较避免小数边界争议。
 */

/** 压深归因：READY 压深安全；THICKNESS_ZERO 纸厚为零；THROUGH 压穿；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    THICKNESS_ZERO,
    THROUGH,

    /** 预留，尚未接线：入参非法当前只置 WeightMark.INVALID 与 reasonCode，未回填本归因。 */
    INVALID,
}

/**
 * 压深结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压深归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否压深安全可用。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 凸高余量 = 纸厚 - 压深。
 * @property through 是否压穿（压深 > 纸厚 ×3/5，等于边界不穿）。
 * @property suggestedDepth 建议压深 = 纸厚 ×3/5。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val through: Boolean,
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [GardeniaweightHost]。 */
sealed interface WeightEvent {

    /** 按压深、纸厚判定；负值落 Failed，纸厚为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空压深结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 安全；THICKNESS_ZERO 纸厚为零；THROUGH 压穿；INVALID 非法。 */
enum class WeightMark {
    READY,
    THICKNESS_ZERO,
    THROUGH,
    INVALID,
}

/** 宿主显式四态：Ready 安全；Degraded 压穿；Empty 纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
