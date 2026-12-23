package io.legado.app.core.host.shelfstucco

/**
 * 书架灰泥饰面纯数据模型（为什么这样做：把灰浆厚度与砂灰比折算成附着力与是否起壳的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有饰面 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 灰泥饰面规格（不可变，外部只读）。
 *
 * @property plasterThicknessMm 灰浆厚度（毫米），钳到 [1, 30]（判据①）。
 * @property sandRatio 砂灰比，钳到 [0, 1]（判据②）。
 */
data class StuccoSpec(
    val plasterThicknessMm: Float,
    val sandRatio: Float,
)

/**
 * 灰泥饰面状态快照（不可变，外部只读）。
 *
 * @property spec 当前饰面规格；未设灰厚时厚度恒 1、砂灰比恒 0（判据⑥ Empty 口径）。
 * @property adhesion 附着力，按判据③折算并钳到 [0, 1]。
 * @property shelling 灰浆厚度 > 24mm 判为起壳（判据④）。
 */
data class StuccoState(
    val spec: StuccoSpec,
    val adhesion: Float,
    val shelling: Boolean,
)

/** 事件封闭集合：灰泥饰面发动作，厚度 / 砂灰比规则收口在 [ShelfstuccoHost]。 */
sealed interface ShelfstuccoEvent {

    /** 设灰浆厚度（毫米）；越界钳到 [1, 30]，连续同厚同砂幂等（判据①⑤）。 */
    data class SetThickness(val t: Float) : ShelfstuccoEvent

    /** 设砂灰比；越界钳到 [0, 1]，连续同砂同厚幂等（判据②⑤）。 */
    data class SetSand(val r: Float) : ShelfstuccoEvent

    /** 复位到未设灰厚态；累计统计不清零。 */
    data object Reset : ShelfstuccoEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 起壳 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfstuccoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 灰浆厚度或砂灰比越界被钳回区间。 */
    CLAMPED,

    /** 灰浆厚度 > 24mm，判为起壳。 */
    SHELLING,

    /** 连续同厚同砂，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shelling）/ Empty（未设灰厚）/ Failed。 */
enum class ShelfstuccoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
