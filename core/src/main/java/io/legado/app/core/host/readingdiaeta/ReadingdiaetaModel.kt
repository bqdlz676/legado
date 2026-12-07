package io.legado.app.core.host.readingdiaeta

/**
 * 日间小屋（diaeta）纯数据模型（为什么这样做：把窗数与遮阳面积折算成昼读照度与是否眩光的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 小屋规格（不可变，外部只读）。
 *
 * @property windows 窗数，钳到 [1, 8]（判据①）。
 * @property shadePct 遮阳面积百分比，钳到 [0, 100]（判据②）。
 */
data class DiaetaSpec(
    val windows: Int,
    val shadePct: Int,
)

/**
 * 小屋状态快照（不可变，外部只读）。
 *
 * @property spec 当前小屋规格；未设窗数时窗数 / 遮阳均取区间下限哨兵，不做 null 兜底。
 * @property luminance 昼读照度归一值，按判据③折算并钳到 [0, 1]。
 * @property glare 照度严格大于 0.85 时判为眩光（判据④）。
 */
data class DiaetaState(
    val spec: DiaetaSpec,
    val luminance: Float,
    val glare: Boolean,
)

/** 事件封闭集合：小屋侧发动作，窗数 / 遮阳规则收口在 [ReadingdiaetaHost]。 */
sealed interface ReadingdiaetaEvent {

    /** 设窗数；越界钳到 [1, 8]，连续同窗同遮阳幂等（判据①⑤）。 */
    data class SetWindows(val n: Int) : ReadingdiaetaEvent

    /** 设遮阳面积百分比；越界钳到 [0, 100]，连续同遮阳同窗幂等（判据②⑤）。 */
    data class SetShade(val pct: Int) : ReadingdiaetaEvent

    /** 复位到未设窗数态；累计统计不清零。 */
    data object Reset : ReadingdiaetaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingdiaetaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 窗数或遮阳百分比越界被钳回区间。 */
    CLAMPED,

    /** 照度 > 0.85，判为眩光。 */
    GLARE,

    /** 连续同窗同遮阳，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或眩光；
 * [Empty] 未设窗数；[Failed] 输入非法。
 */
enum class ReadingdiaetaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
