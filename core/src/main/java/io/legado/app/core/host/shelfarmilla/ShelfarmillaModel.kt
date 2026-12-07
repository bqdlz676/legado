package io.legado.app.core.host.shelfarmilla

/**
 * 环饰纯数据模型（为什么这样做：把环径与箍数折算成饰带张力与是否松脱的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 环饰规格（不可变，外部只读）。
 *
 * @property ringDiameterMm 环径（mm），钳到 [10, 240]（判据①）。
 * @property bandCount 箍数，钳到 [1, 12]（判据②）。
 */
data class ArmillaSpec(
    val ringDiameterMm: Float,
    val bandCount: Int,
)

/**
 * 环饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前环饰规格；未设环径时环径恒 0、箍数 0（判据⑥ Empty 口径）。
 * @property tension 饰带张力，按判据③折算并钳到 [0, 1]。
 * @property loose 箍数 < 2 判为松脱（判据④）。
 */
data class ArmillaState(
    val spec: ArmillaSpec,
    val tension: Float,
    val loose: Boolean,
)

/** 事件封闭集合：环饰发动作，环径 / 箍数规则收口在 [ShelfarmillaHost]。 */
sealed interface ShelfarmillaEvent {

    /** 设环径；越界钳到 [10, 240]，连续同环径同箍数幂等（判据①⑤）。 */
    data class SetRing(val v: Float) : ShelfarmillaEvent

    /** 设箍数；越界钳到 [1, 12]，连续同箍数同环径幂等（判据②⑤）。 */
    data class SetBands(val n: Int) : ShelfarmillaEvent

    /** 复位到未设环径态；累计统计不清零。 */
    data object Reset : ShelfarmillaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 松脱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfarmillaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 环径或箍数越界被钳回。 */
    CLAMPED,

    /** 箍数低于松脱阈值，判松脱。 */
    LOOSE,

    /** 连续同环径同箍数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设环径）/ Failed。 */
enum class ShelfarmillaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
