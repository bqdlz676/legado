package io.legado.app.core.host.readingstoa

/**
 * 阅读柱廊纯数据模型（为什么这样做：把开间数与檐高折算成遮阳游走与是否闷热的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读柱廊规格（不可变，外部只读）。
 *
 * @property bayCount 开间数，钳到 [3, 40]（判据①）。
 * @property eaveHeightMm 檐高（毫米），钳到 [2000, 8000]（判据②）。
 */
data class StoaSpec(
    val bayCount: Int,
    val eaveHeightMm: Int,
)

/**
 * 阅读柱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前柱廊规格；未设开间时开间恒下限 3、檐高恒下限 2000（判据⑥ Empty 口径）。
 * @property shadeWalk 遮阳游走，按判据③折算并钳到 [0, 1]。
 * @property stuffy 檐高 < 2500 时判为闷热（判据④）。
 */
data class StoaState(
    val spec: StoaSpec,
    val shadeWalk: Float,
    val stuffy: Boolean,
)

/** 事件封闭集合：柱廊发动作，开间 / 檐高规则收口在 [ReadingstoaHost]。 */
sealed interface ReadingstoaEvent {

    /** 设开间数；越界钳到 [3, 40]，连同檐高幂等（判据①⑤）。 */
    data class SetBays(val n: Int) : ReadingstoaEvent

    /** 设檐高（毫米）；越界钳到 [2000, 8000]，连同开间幂等（判据②⑤）。 */
    data class SetEave(val v: Int) : ReadingstoaEvent

    /** 复位到未设开间态；累计统计不清零。 */
    data object Reset : ReadingstoaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 闷热 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingstoaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开间或檐高越界被钳回区间。 */
    CLAMPED,

    /** 檐高 < 2500，判为闷热。 */
    STUFFY,

    /** 连同开间檐高一致，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stuffy）/ Empty（未设开间）/ Failed。 */
enum class ReadingstoaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
