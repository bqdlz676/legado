package io.legado.app.core.host.shelfovolo

/**
 * 书架凸圆线纯数据模型（为什么这样做：把凸圆高与间距归一后的圆凸张力、压扁判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凸圆线规格（不可变，外部只读）。
 *
 * @property ovoloHeightMm 凸圆高，钳到 [2, 30]（判据①）。
 * @property gapMm 间距，钳到 [2, 40]（判据②）。
 */
data class OvoloSpec(
    val ovoloHeightMm: Float,
    val gapMm: Float,
)

/**
 * 凸圆线状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设凸高时凸高取下限、间距取下限（判据⑥ Empty）。
 * @property tension 圆凸张力归一值，钳到 [0, 1]（判据③）。
 * @property flattened 是否压扁；凸圆高 < 5 为 true（判据④）。
 */
data class OvoloState(
    val spec: OvoloSpec,
    val tension: Float,
    val flattened: Boolean,
)

/** 事件封闭集合：排版侧发动作，凸圆规则收口在 [ShelfovoloHost]。 */
sealed interface ShelfovoloEvent {

    /** 设凸圆高；越界钳到 [2, 30]，同高同距幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfovoloEvent

    /** 设间距；越界钳到 [2, 40]，同高同距幂等（判据②⑤）。 */
    data class SetGap(val g: Float) : ShelfovoloEvent

    /** 复位到无凸高态；累计统计不清零。 */
    data object Reset : ShelfovoloEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 压扁 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ShelfovoloMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 凸圆高或间距越界被钳回。 */
    CLAMPED,

    /** 凸圆高低于压扁闸门。 */
    FLATTENED,

    /** 连续同高同距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flattened）/ Empty（未设凸高）/ Failed。 */
enum class ShelfovoloStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
