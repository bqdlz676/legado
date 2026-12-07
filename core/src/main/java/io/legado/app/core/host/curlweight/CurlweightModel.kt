package io.legado.app.core.host.curlweight

/**
 * 螭龙卷身压深配比模型：压深与纸厚推凸高、是否压穿与建议压深，纯 JVM 纯整数。
 *
 * 为什么压穿用五三比较：压深 > 纸厚 3/5 等价于压深 * 5 > 纸厚 * 3，
 * 整数乘法避开分数；等于边界不判穿，建议压深取纸厚 * 3 / 5 的整数商。
 */

/** 压深归因：READY 压深正常；NO_PRESS 压深为零；PIERCE 压穿纸面；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    NO_PRESS,
    PIERCE,
    INVALID,
}

/**
 * 压深配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压深归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常起凸不穿纸。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property raisedHeight 凸高（压深与纸厚取小，起凸不越纸厚）。
 * @property remainingThickness 余厚（纸厚 - 压深，压穿后记 0）。
 * @property pierced 是否压穿（压深 * 5 > 纸厚 * 3）。
 * @property advisedDepth 建议压深（纸厚 * 3 / 5 的整数商）。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val raisedHeight: Int,
    val remainingThickness: Int,
    val pierced: Boolean,
    val advisedDepth: Int,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [CurlweightHost]。 */
sealed interface WeightEvent {

    /** 按压深、纸厚配比；负值或纸厚为零落 Failed，压深为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空压深结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 正常；NO_PRESS 压深为零；PIERCE 压穿；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    NO_PRESS,
    PIERCE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 压穿；Empty 压深为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
