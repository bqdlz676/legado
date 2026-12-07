package io.legado.app.core.host.shelfvitta

/**
 * 束带（vitta）纯数据模型（为什么这样做：把带宽、系结数与折算出的束缚牢固度 / 是否散边
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 束带规格（不可变，外部只读）。
 *
 * @property bandMm 带宽（毫米），钳到 [20, 200]，越界计 clamped（判据①）。
 * @property ties 系结数，钳到 [1, 8]，越界计 clamped（判据②）。
 */
data class VittaSpec(
    val bandMm: Int,
    val ties: Int,
)

/**
 * 束带状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property binding 束缚牢固度 = 带宽/200×0.45 + 系结数/8×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property fraying 是否散边；带宽 < 40 时 fraying=true，计 fraying（判据④）。
 */
data class VittaState(
    val spec: VittaSpec,
    val binding: Float,
    val fraying: Boolean,
)

/** 事件封闭集合：束带侧发动作，钳制、散边与幂等校验规则收口在 [ShelfvittaHost]。 */
sealed interface VittaEvent {

    /** 设带宽（毫米）；钳到 [20, 200]，越界计 clamped（判据①）。 */
    data class SetBand(val mm: Int) : VittaEvent

    /** 设系结数；钳到 [1, 8]，越界计 clamped（判据②）。 */
    data class SetTies(val n: Int) : VittaEvent

    /** 复位到未设带宽态；累计统计不清零。 */
    data object Reset : VittaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 散边 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfvittaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 带宽或系结数越界被钳回区间。 */
    CLAMPED,

    /** 带宽 < 40，束带散边。 */
    FRAYING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设带宽 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / fraying）/ Empty（未设带宽）/ Failed。 */
enum class ShelfvittaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
