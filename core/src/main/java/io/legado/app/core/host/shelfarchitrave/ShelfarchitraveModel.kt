package io.legado.app.core.host.shelfarchitrave

/**
 * 檐枋（architrave）纯数据模型（为什么这样做：把梁高与跨度折算成承托刚度与是否下垂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 檐枋规格（不可变，外部只读）。
 *
 * @property beamHeightMm 梁高（mm），钳到 [80, 600]（判据①）。
 * @property spanMm 跨度（mm），钳到 [600, 6000]（判据②）。
 */
data class ArchitraveSpec(
    val beamHeightMm: Float,
    val spanMm: Int,
)

/**
 * 檐枋状态快照（不可变，外部只读）。
 *
 * @property spec 当前檐枋规格；未设梁高时梁高恒 0、跨度恒 0（判据⑥ Empty 口径）。
 * @property stiffness 承托刚度归一值，钳到 [0, 1]（判据③）。
 * @property sagging 跨度严格大于 4500mm 判为下垂（判据④）。
 */
data class ArchitraveState(
    val spec: ArchitraveSpec,
    val stiffness: Float,
    val sagging: Boolean,
)

/** 事件封闭集合：檐枋发动作，承托规则收口在 [ShelfarchitraveHost]。 */
sealed interface ShelfarchitraveEvent {

    /** 设梁高；越界钳到 [80, 600]，连续同梁高同跨度幂等（判据①⑤）。 */
    data class SetBeam(val mm: Float) : ShelfarchitraveEvent

    /** 报跨度；越界钳到 [600, 6000]，连续同跨度同梁高幂等（判据②⑤）。 */
    data class SetSpan(val mm: Int) : ShelfarchitraveEvent

    /** 复位到未设梁高态；累计统计不清零。 */
    data object Reset : ShelfarchitraveEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 下垂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfarchitraveMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 梁高或跨度越界被钳回。 */
    CLAMPED,

    /** 跨度过长，檐枋判下垂。 */
    SAGGING,

    /** 连续同梁高同跨度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sagging）/ Empty（未设梁高）/ Failed。 */
enum class ShelfarchitraveStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
