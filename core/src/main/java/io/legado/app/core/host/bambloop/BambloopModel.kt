package io.legado.app.core.host.bambloop

/**
 * 竹节纹排节模型：总高与节距推节数、末节余高与是否需截短，纯 JVM 纯整数，本包独立声明。
 *
 * 为什么纯整数：压印排版只在整型尺寸上落刀，浮点误差会让末节余高在边界上反复横跳。
 */

/** 排节归因：READY 排妥；HEIGHT_ZERO 总高为零；SHORT_TAIL 末节余高不足半节；INVALID 入参非法。 */
enum class LoopReason {
    READY,
    HEIGHT_ZERO,
    SHORT_TAIL,
    INVALID,
}

/**
 * 排节结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排节归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出竹节纹。
 * @property totalHeight 竹纹总高（入参原值）。
 * @property pitch 节距（入参原值）。
 * @property segmentCount 满节节数（总高除以节距的整数商）。
 * @property remainder 末节余高（总高对节距取模）。
 * @property needTrim 末节余高不足半节，是否需截短重排。
 */
data class LoopResolution(
    val reason: LoopReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val totalHeight: Int,
    val pitch: Int,
    val segmentCount: Int,
    val remainder: Int,
    val needTrim: Boolean,
)

/** 事件封闭集合：壳层发动作，排节规则收口在 [BambloopHost]。 */
sealed interface LoopEvent {

    /** 按总高、节距排节；负值或节距为零落 Failed，总高为零落 Empty，末节过短落 Degraded。 */
    data class Inspect(
        val totalHeight: Int,
        val pitch: Int,
        val nowMs: Long,
    ) : LoopEvent

    /** 复位：清空排节结论（累计统计不清零）。 */
    data object Reset : LoopEvent
}

/** 收口标记：READY 排妥；HEIGHT_ZERO 总高为零；SHORT_TAIL 末节过短；INVALID 入参非法。 */
enum class LoopMark {
    READY,
    HEIGHT_ZERO,
    SHORT_TAIL,
    INVALID,
}

/** 宿主显式四态：Ready 排妥；Degraded 末节过短需截短；Empty 总高为零；Failed 入参非法。 */
sealed interface LoopStage {

    data object Ready : LoopStage

    data object Degraded : LoopStage

    data object Empty : LoopStage

    data object Failed : LoopStage
}
