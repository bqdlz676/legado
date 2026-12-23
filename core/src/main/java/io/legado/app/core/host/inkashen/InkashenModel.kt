package io.legado.app.core.host.inkashen

/**
 * 墨灰纯数据模型（为什么这样做：把灰面覆盖比与墨冷度折算成萧索程度与是否死灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨灰规格（不可变，外部只读）。
 *
 * @property ashCoverRatio 灰面覆盖比，钳到 [0, 1]（判据①）。
 * @property inkColdness 墨冷度，钳到 [0, 1]（判据②）。
 */
data class AshenSpec(
    val ashCoverRatio: Float,
    val inkColdness: Float,
)

/**
 * 墨灰状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨灰规格；未设覆盖比时覆盖比恒 0、冷度恒 0（判据⑥ Empty 口径）。
 * @property desolation 萧索程度，按判据③折算并钳到 [0, 1]。
 * @property deadGray 萧索 > 0.85 判为死灰（判据④）。
 */
data class AshenState(
    val spec: AshenSpec,
    val desolation: Float,
    val deadGray: Boolean,
)

/** 事件封闭集合：墨灰发动作，覆盖比 / 冷度规则收口在 [InkashenHost]。 */
sealed interface InkashenEvent {

    /** 设灰面覆盖比；越界钳到 [0, 1]，连续同覆盖同冷度幂等（判据①⑤）。 */
    data class SetCover(val c: Float) : InkashenEvent

    /** 设墨冷度；越界钳到 [0, 1]，连续同冷度同覆盖幂等（判据②⑤）。 */
    data class SetColdness(val k: Float) : InkashenEvent

    /** 复位到未设覆盖比态；累计统计不清零。 */
    data object Reset : InkashenEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 死灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkashenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 覆盖比或冷度越界被钳回区间。 */
    CLAMPED,

    /** 萧索 > 0.85，判为死灰。 */
    DEAD_GRAY,

    /** 连续同覆盖同冷度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / deadGray）/ Empty（未设覆盖比）/ Failed。 */
enum class InkashenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
