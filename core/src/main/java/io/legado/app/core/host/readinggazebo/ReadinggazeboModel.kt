package io.legado.app.core.host.readinggazebo

/**
 * 阅读凉亭纯数据模型（为什么这样做：把亭宽与柱距折算成通透度与是否穿风的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凉亭规格（不可变，外部只读）。
 *
 * @property pavilionDp 亭宽（dp），钳到 [300, 1200]（判据①）。
 * @property postSpacingDp 柱距（dp），钳到 [120, 600]（判据②）。
 */
data class GazeboSpec(
    val pavilionDp: Float,
    val postSpacingDp: Float,
)

/**
 * 凉亭状态快照（不可变，外部只读）。
 *
 * @property spec 当前凉亭规格；未设亭宽时亭宽恒 0、柱距 0（判据⑥ Empty 口径）。
 * @property openness 通透度归一值，钳到 [0, 1]，负数钳 0（判据③）。
 * @property drafty 通透度 > 0.6 判为穿风（判据④）。
 */
data class GazeboState(
    val spec: GazeboSpec,
    val openness: Float,
    val drafty: Boolean,
)

/** 事件封闭集合：凉亭发动作，亭宽 / 柱距钳制、通透与穿风判定收口在 [ReadinggazeboHost]。 */
sealed interface ReadinggazeboEvent {

    /** 设亭宽；越界钳到 [300, 1200]，连续同亭宽同柱距幂等（判据①⑤）。 */
    data class SetPavilion(val w: Float) : ReadinggazeboEvent

    /** 设柱距；越界钳到 [120, 600]，连续同柱距同亭宽幂等（判据②⑤）。 */
    data class SetPost(val d: Float) : ReadinggazeboEvent

    /** 复位到未设亭宽态；累计统计不清零。 */
    data object Reset : ReadinggazeboEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 穿风 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggazeboMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 亭宽或柱距越界被钳回。 */
    CLAMPED,

    /** 通透度大于 0.6，凉亭穿风。 */
    DRAFTY,

    /** 连续同亭宽同柱距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / drafty）/ Empty（未设亭宽）/ Failed。 */
enum class ReadinggazeboStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
