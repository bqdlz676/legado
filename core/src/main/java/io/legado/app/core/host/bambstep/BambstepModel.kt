package io.legado.app.core.host.bambstep

/**
 * 竹节纹节径配比模型：节距与节径推每节长、节径比（千分比）与是否过细，纯 JVM 纯整数。
 *
 * 为什么用千分比：节径比常落在个位数百分比，乘 1000 取整可避开小数，阈值 300 即 0.300。
 */

/** 配比归因：READY 配比正常；DIAMETER_ZERO 节径为零；TOO_THIN 节径比过细；INVALID 入参非法。 */
enum class StepReason {
    READY,
    DIAMETER_ZERO,
    TOO_THIN,
    INVALID,
}

/**
 * 配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出竹节纹。
 * @property pitch 节距（入参原值）。
 * @property nodeDiameter 节径（入参原值）。
 * @property segmentLength 每节长（由节距定长）。
 * @property ratioPerMille 节径比千分比 = 节径 * 1000 / 节距（整数商）。
 * @property thin 节径比是否过细（< 300）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val pitch: Int,
    val nodeDiameter: Int,
    val segmentLength: Int,
    val ratioPerMille: Int,
    val thin: Boolean,
)

/** 事件封闭集合：壳层发动作，配比规则收口在 [BambstepHost]。 */
sealed interface StepEvent {

    /** 按节距、节径配比；负值或节距为零落 Failed，节径为零落 Empty，过细落 Degraded。 */
    data class Inspect(
        val pitch: Int,
        val nodeDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；DIAMETER_ZERO 节径为零；TOO_THIN 过细；INVALID 入参非法。 */
enum class StepMark {
    READY,
    DIAMETER_ZERO,
    TOO_THIN,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过细；Empty 节径为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
