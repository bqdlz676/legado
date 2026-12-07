package io.legado.app.core.host.shelfarmatura

/**
 * 承重骨架纯数据模型（为什么这样做：把骨架构件数与节点刚度折算成骨架完整度与是否缺件的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨架规格（不可变，外部只读）。
 *
 * @property memberCount 骨架构件数，钳到 [3, 60]（判据①）。
 * @property nodeStiffness 节点刚度，钳到 [0, 1]（判据②）。
 */
data class ArmaturaSpec(
    val memberCount: Int,
    val nodeStiffness: Float,
)

/**
 * 骨架状态快照（不可变，外部只读）。
 *
 * @property spec 当前骨架规格；未设构件时构件数恒 3、刚度恒 0（判据⑥ Empty 口径）。
 * @property integrity 骨架完整度，按判据③折算并钳到 [0, 1]。
 * @property missingMember 构件数 < 6 判为缺件（判据④）。
 */
data class ArmaturaState(
    val spec: ArmaturaSpec,
    val integrity: Float,
    val missingMember: Boolean,
)

/** 事件封闭集合：骨架发动作，构件 / 刚度规则收口在 [ShelfarmaturaHost]。 */
sealed interface ShelfarmaturaEvent {

    /** 设骨架构件数；越界钳到 [3, 60]，连续同参幂等（判据①⑤）。 */
    data class SetMembers(val n: Int) : ShelfarmaturaEvent

    /** 设节点刚度；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetStiffness(val v: Float) : ShelfarmaturaEvent

    /** 复位到未设构件态；累计统计不清零。 */
    data object Reset : ShelfarmaturaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 缺件 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfarmaturaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 构件数或节点刚度越界被钳回区间。 */
    CLAMPED,

    /** 构件数 < 6，判为缺件。 */
    MISSING,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / missingMember）/ Empty（未设构件）/ Failed。 */
enum class ShelfarmaturaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
