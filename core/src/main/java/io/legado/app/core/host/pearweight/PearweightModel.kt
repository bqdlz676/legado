package io.legado.app.core.host.pearweight

/**
 * 梨花纹压印压深计量模型：压深与纸厚推凸高、是否压穿、建议压深，纯 JVM 纯整数。
 *
 * 为什么用交叉相乘判穿：阈值是纸厚的 3/5，压深 *5 > 纸厚 *3 即压穿；先判纸厚为零再运算，避免浮点与除零。
 */

/** 压深归因：READY 压深安全；THICK_ZERO 纸厚为零；PIERCED 已压穿；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    THICK_ZERO,
    PIERCED,
    INVALID,
}

/**
 * 压深结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压深归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常压印。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 凸高 = 纸厚 - 压深，压穿时托底为 0。
 * @property pierced 是否压穿（压深 *5 > 纸厚 *3）。
 * @property suggestedDepth 建议压深：压穿时取纸厚 *3 /5，安全态维持现状。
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
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [PearweightHost]。 */
sealed interface WeightEvent {

    /** 按压深、纸厚计量；负值落 Failed，纸厚为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空压深结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 安全；THICK_ZERO 纸厚为零；PIERCED 压穿；INVALID 非法。 */
enum class WeightMark {
    READY,
    THICK_ZERO,
    PIERCED,
    INVALID,
}

/** 宿主显式四态：Ready 安全；Degraded 压穿；Empty 纸厚为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
