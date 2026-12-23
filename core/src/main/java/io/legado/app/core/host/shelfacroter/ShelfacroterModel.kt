package io.legado.app.core.host.shelfacroter

/**
 * 山花角饰纯数据模型（为什么这样做：把饰高与翼展折算成收顶尖势与是否失衡的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 山花角饰规格（不可变，外部只读）。
 *
 * @property ornamentHeightMm 饰高（毫米），钳到 [20, 320]（判据①）。
 * @property spreadMm 翼展（毫米），钳到 [20, 260]（判据②）。
 */
data class AcroterSpec(
    val ornamentHeightMm: Float,
    val spreadMm: Float,
)

/**
 * 山花角饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设饰高时饰高恒取下限、翼展恒取下限（判据⑥ Empty 口径）。
 * @property apex 收顶尖势归一值，按判据③折算并钳到 [0, 1]。
 * @property unbalanced 饰高 > 翼展×2 时判为失衡（判据④）。
 */
data class AcroterState(
    val spec: AcroterSpec,
    val apex: Float,
    val unbalanced: Boolean,
)

/** 事件封闭集合：山花角饰发动作，饰高 / 翼展规则收口在 [ShelfacroterHost]。 */
sealed interface ShelfacroterEvent {

    /** 设饰高（毫米）；越界钳到 [20, 320]，连续同高同展幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelfacroterEvent

    /** 设翼展（毫米）；越界钳到 [20, 260]，连续同展同高幂等（判据②⑤）。 */
    data class SetSpread(val v: Float) : ShelfacroterEvent

    /** 复位到未设饰高态；累计统计不清零。 */
    data object Reset : ShelfacroterEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfacroterMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 饰高或翼展越界被钳回区间。 */
    CLAMPED,

    /** 饰高 > 翼展×2，判为失衡。 */
    UNBALANCED,

    /** 连续同高同展，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unbalanced）/ Empty（未设饰高）/ Failed。 */
enum class ShelfacroterStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
