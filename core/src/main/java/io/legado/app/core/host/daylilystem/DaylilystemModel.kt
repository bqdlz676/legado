package io.legado.app.core.host.daylilystem

/**
 * 萱草纹压印·茎段弯度模型：茎段数、段长与各段弯度（整数度）推每段偏移、总弯量与是否出框，纯 JVM 纯整数。
 *
 * 为什么弯度走 Long 累加：多段弯度求和可能超出 Int 量程，累加器用 Long 防整型溢出。
 */

/** 转折归因：READY 弯度合度；OUT_OF_FRAME 出框；NO_SEGMENT 茎段为零；INVALID 入参非法。 */
enum class StemReason {
    READY,
    OUT_OF_FRAME,
    NO_SEGMENT,
    INVALID,
}

/**
 * 茎段转折结论（全部整数，禁 null 兜底）。
 *
 * @property reason 转折归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落萱草茎段。
 * @property segmentCount 茎段数（入参原值）。
 * @property segmentLength 段长（入参原值）。
 * @property totalBend 总弯量 = 各段弯度之和（整数度，Long 累加）。
 * @property perSegmentOffset 首段横向偏移 = 段长 × 首段弯度 / 30（整数商）。
 * @property maxOffset 累计横向偏移峰值（整数像素）。
 * @property outOfFrame 是否出框：总弯量 >24 度或累计偏移 >120 像素。
 * @property advisedBend 建议弯度上限 = 24 度。
 */
data class StemResolution(
    val reason: StemReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val segmentCount: Int,
    val segmentLength: Int,
    val totalBend: Long,
    val perSegmentOffset: Int,
    val maxOffset: Int,
    val outOfFrame: Boolean,
    val advisedBend: Int,
)

/** 事件封闭集合：壳层发动作，转折规则收口在 [DaylilystemHost]。 */
sealed interface StemEvent {

    /** 按茎段数、段长与各段弯度收口；负值落 Failed，段数为零落 Empty，出框落 Degraded。 */
    data class Inspect(
        val segmentCount: Int,
        val segmentLength: Int,
        val bends: List<Int>,
        val nowMs: Long,
    ) : StemEvent

    /** 复位：清空转折结论（累计统计不清零）。 */
    data object Reset : StemEvent
}

/** 收口标记：READY 合度；OUT_OF_FRAME 出框；NO_SEGMENT 无茎段；INVALID 入参非法。 */
enum class StemMark {
    READY,
    OUT_OF_FRAME,
    NO_SEGMENT,
    INVALID,
}

/** 宿主显式四态：Ready 弯度合度；Degraded 出框；Empty 茎段为零；Failed 入参非法。 */
sealed interface StemStage {

    data object Ready : StemStage

    data object Degraded : StemStage

    data object Empty : StemStage

    data object Failed : StemStage
}
