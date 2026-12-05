package io.legado.app.core.host.shelfpost

/**
 * 书架侧柱纯数据模型（为什么这样做：把立柱柱径与侧向进深折算的侧向稳定度、是否需斜撑
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 侧柱规格（不可变，外部只读）。
 *
 * @property postDiameterMm 柱径（mm），钳到 [20, 120]，越界计 clamped（判据①）。
 * @property sideDepthMm 侧向进深（mm），钳到 [150, 600]，越界计 clamped（判据②）。
 */
data class PostSpec(
    val postDiameterMm: Float,
    val sideDepthMm: Float,
)

/**
 * 侧柱状态快照（不可变，外部只读）。
 *
 * @property spec 当前侧柱规格。
 * @property stability 侧向稳定度 = min(1, 柱径/120 × 0.5 + (1 − 进深/600) × 0.5)，钳到 [0, 1]（判据③）。
 * @property needsBrace 稳定度 < 0.35 时为 true，计 needsBrace（判据④）。
 */
data class PostState(
    val spec: PostSpec,
    val stability: Float,
    val needsBrace: Boolean,
)

/** 事件封闭集合：排版侧发动作，柱径 / 进深钳制与斜撑判定规则收口在 [ShelfpostHost]。 */
sealed interface ShelfpostEvent {

    /** 设柱径（mm）；钳到 [20, 120]，越界计 clamped（判据①⑤）。 */
    data class SetDiameter(val d: Float) : ShelfpostEvent

    /** 设侧向进深（mm）；钳到 [150, 600]，越界计 clamped（判据②⑤）。 */
    data class SetDepth(val s: Float) : ShelfpostEvent

    /** 复位到未设柱径态；累计统计不清零。 */
    data object Reset : ShelfpostEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 稳定不足需斜撑 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ShelfpostMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱径或进深越界被钳回区间。 */
    CLAMPED,

    /** 稳定度不足阈值，需加斜撑。 */
    NEEDS_BRACE,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsBrace）/ Empty（未设柱径）/ Failed。 */
enum class ShelfpostStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
