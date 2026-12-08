package io.legado.app.core.host.knotweedweight

/**
 * 蓼穗纹压深配比模型：压深与纸厚推凸高、是否压穿与建议压深，纯 JVM 纯整数。
 *
 * 为什么阈值写成 3/5：压深超过纸厚五分之三即有压穿风险，用乘五比三的整数比较避免分数。
 */

/** 压深归因：READY 压深安全；NO_PRESS 压深为零；PIERCE 疑似压穿；INVALID 入参非法。 */
enum class WeightReason {
    READY,
    NO_PRESS,
    PIERCE,
    INVALID,
}

/**
 * 压深结论（全部整数，禁 null 兜底）。
 *
 * @property reason 压深归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出蓼穗纹压印。
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property reliefHeight 凸高；压深未及纸厚时为纸厚减压深，压深及纸厚后记 0。
 * @property pierce 是否压穿（压深 > 纸厚 3/5）。
 * @property advisedDepth 建议压深上限 = 纸厚 * 3 / 5（整数商）。
 * @property capturedAt 事件时间戳，由调用方入参透传，不读系统钟。
 */
data class WeightResolution(
    val reason: WeightReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pressDepth: Int,
    val paperThickness: Int,
    val reliefHeight: Int,
    val pierce: Boolean,
    val advisedDepth: Int,
    val capturedAt: Long,
)

/** 事件封闭集合：壳层发动作，压深规则收口在 [KnotweedweightHost]。 */
sealed interface WeightEvent {

    /** 按压深、纸厚收口；负值或纸厚为零落 Failed，压深为零落 Empty，压穿落 Degraded。 */
    data class Inspect(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空压深结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 收口标记：READY 安全；NO_PRESS 压深为零；PIERCE 压穿；INVALID 入参非法。 */
enum class WeightMark {
    READY,
    NO_PRESS,
    PIERCE,
    INVALID,
}

/** 宿主显式四态：Ready 安全；Degraded 压穿风险；Empty 压深为零；Failed 入参非法。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Degraded : WeightStage

    data object Empty : WeightStage

    data object Failed : WeightStage
}
