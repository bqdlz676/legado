package io.legado.app.core.host.readingvestry

/**
 * 阅读圣器室纯数据模型（为什么这样做：把册函数与密存等级折算成珍藏度与是否霉变的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圣器室规格（不可变，外部只读）。
 *
 * @property codexCount 册函数，钳到 [1, 120]（判据①）。
 * @property sealGrade 密存等级，钳到 [0, 5]（判据②）。
 */
data class VestrySpec(
    val codexCount: Int,
    val sealGrade: Int,
)

/**
 * 圣器室状态快照（不可变，外部只读）。
 *
 * @property spec 当前圣器室规格；未设册函时册数恒下限 1、等级恒 0（判据⑥ Empty 口径）。
 * @property preciousness 珍藏度，按判据③折算并钳到 [0, 1]。
 * @property mouldy 等级 ≤ 1 且册数 > 80 判为霉变（判据④）。
 */
data class VestryState(
    val spec: VestrySpec,
    val preciousness: Float,
    val mouldy: Boolean,
)

/** 事件封闭集合：圣器室发动作，册函 / 密存规则收口在 [ReadingvestryHost]。 */
sealed interface ReadingvestryEvent {

    /** 设册函数；越界钳到 [1, 120]，连续同册同级幂等（判据①⑤）。 */
    data class SetCodex(val n: Int) : ReadingvestryEvent

    /** 设密存等级；越界钳到 [0, 5]，连续同级同册幂等（判据②⑤）。 */
    data class SetSeal(val g: Int) : ReadingvestryEvent

    /** 复位到未设册函态；累计统计不清零。 */
    data object Reset : ReadingvestryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 霉变 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingvestryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 册函数或密存等级越界被钳回区间。 */
    CLAMPED,

    /** 等级 ≤ 1 且册数 > 80，判为霉变。 */
    MOULDY,

    /** 连续同册同级，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / mouldy）/ Empty（未设册函）/ Failed。 */
enum class ReadingvestryStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
