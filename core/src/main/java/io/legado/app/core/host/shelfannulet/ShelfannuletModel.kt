package io.legado.app.core.host.shelfannulet

/**
 * 书架小圆环饰纯数据模型（为什么这样做：把环数与环间国际距折算成环带匀净与是否缺环的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 环饰规格（不可变，外部只读）。
 *
 * @property ringCount 环数，钳到 [2, 40]（判据①）。
 * @property spacingMm 环间国际距（mm），钳到 [1, 24]（判据②）。
 */
data class AnnuletSpec(
    val ringCount: Int,
    val spacingMm: Float,
)

/**
 * 环饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前环饰规格；未设环数时环数恒 0、间距恒 0f（判据⑥ Empty 口径）。
 * @property evenness 环带匀净归一值，钳到 [0, 1]（判据③）。
 * @property missing 匀净严格低于 0.25 时判缺环（判据④）。
 */
data class AnnuletState(
    val spec: AnnuletSpec,
    val evenness: Float,
    val missing: Boolean,
)

/** 事件封闭集合：书架小圆环饰发动作，匀净折算与缺环判定收口在 [ShelfannuletHost]。 */
sealed interface ShelfannuletEvent {

    /** 设环数；越界钳到 [2, 40]，连续同环数同间距幂等（判据①⑤）。 */
    data class SetRings(val n: Int) : ShelfannuletEvent

    /** 设环间距；越界钳到 [1, 24]，连续同间距同环数幂等（判据②⑤）。 */
    data class SetSpacing(val s: Float) : ShelfannuletEvent

    /** 复位到未设环数态；累计统计不清零。 */
    data object Reset : ShelfannuletEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 缺环 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfannuletMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 环数或间距越界被钳回。 */
    CLAMPED,

    /** 匀净低于缺环闸门，判缺环。 */
    MISSING,

    /** 连续同环数同间距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / missing）/ Empty（未设环数）/ Failed。 */
enum class ShelfannuletStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
