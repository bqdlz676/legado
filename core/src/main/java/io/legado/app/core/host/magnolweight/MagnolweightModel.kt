package io.legado.app.core.host.magnolweight

/**
 * 玉兰纹压深与纸厚模型：压深、纸厚推凸高、是否压穿与建议压深，纯 JVM 纯整数。
 *
 * 为什么凸高取整数分度：压辊按整格分度，小数凸高无法转成压档，故一律整数商。
 */

/** 压印归因：READY 压深安全；PUNCTURED 压穿纸面；DEPTH_ZERO 压深为零；PAPER_ZERO 纸厚为零；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    PUNCTURED,
    DEPTH_ZERO,
    PAPER_ZERO,
    INVALID,
}

/**
 * 压印结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压印归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可安全压印。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property embossHeight 凸高 = 压深 - 纸厚 / 5（扣纸垫损耗，不为负）。
 * @property threshold 压穿阈值 = 纸厚 × 3 / 5。
 * @property punctured 是否压穿（压深 > 阈值）。
 * @property suggestedDepth 建议压深：压穿时回到阈值，其余维持压深。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val embossHeight: Int,
    val threshold: Int,
    val punctured: Boolean,
    val suggestedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压印规则收口在 [MagnolweightHost]。 */
sealed interface WeightEvent {

    /** 按压深、纸厚判定；负值落 Failed，零值落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空压印结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 安全；PUNCTURED 压穿；DEPTH_ZERO 压深为零；PAPER_ZERO 纸厚为零；INVALID 非法。 */
enum class WeightMark {
    READY,
    PUNCTURED,
    DEPTH_ZERO,
    PAPER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 安全；Degraded 压穿；Empty 零值；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
