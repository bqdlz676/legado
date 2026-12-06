package io.legado.app.core.host.shelfvoussoir

/**
 * 书架楔拱石纯数据模型（为什么这样做：把楔数与灰缝厚折算成拱圈密实度与是否错缝的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 楔拱石规格（不可变，外部只读）。
 *
 * @property voussoirCount 楔数，钳到 [3, 31]（判据①）。
 * @property jointMm 灰缝厚（毫米），钳到 [1, 20]（判据②）。
 */
data class VoussoirSpec(
    val voussoirCount: Int,
    val jointMm: Float,
)

/**
 * 楔拱石状态快照（不可变，外部只读）。
 *
 * @property spec 当前楔拱石规格；未设楔数时楔数恒下限 3、灰缝恒下限 1（判据⑥ Empty 口径）。
 * @property tightness 拱圈密实度，按判据③折算并钳到 [0, 1]。
 * @property misaligned 灰缝厚 > 12 判为错缝（判据④）。
 */
data class VoussoirState(
    val spec: VoussoirSpec,
    val tightness: Float,
    val misaligned: Boolean,
)

/** 事件封闭集合：楔拱石发动作，楔数 / 灰缝规则收口在 [ShelfvoussoirHost]。 */
sealed interface ShelfvoussoirEvent {

    /** 设楔数；越界钳到 [3, 31]，连续同楔同缝幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelfvoussoirEvent

    /** 设灰缝厚（毫米）；越界钳到 [1, 20]，连续同缝同楔幂等（判据②⑤）。 */
    data class SetJoint(val j: Float) : ShelfvoussoirEvent

    /** 复位到未设楔数态；累计统计不清零。 */
    data object Reset : ShelfvoussoirEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 错缝 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfvoussoirMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 楔数或灰缝厚越界被钳回区间。 */
    CLAMPED,

    /** 灰缝厚 > 12，判为错缝。 */
    MISALIGNED,

    /** 连续同楔同缝，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / misaligned）/ Empty（未设楔数）/ Failed。 */
enum class ShelfvoussoirStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
