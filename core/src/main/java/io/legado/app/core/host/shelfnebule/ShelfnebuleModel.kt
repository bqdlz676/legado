package io.legado.app.core.host.shelfnebule

/**
 * 波形线纯数据模型（为什么这样做：把波齿数与波深折算成线脚起伏度与是否呆板的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 波形线规格（不可变，外部只读）。
 *
 * @property toothCount 波齿数，钳到 [6, 60]（判据①）。
 * @property waveDepthMm 波深（毫米），钳到 [0, 12]（判据②）。
 */
data class NebuleSpec(
    val toothCount: Int,
    val waveDepthMm: Float,
)

/**
 * 波形线状态快照（不可变，外部只读）。
 *
 * @property spec 当前波形线规格；未设波齿时波齿恒 6、波深恒 0（判据⑥ Empty 口径）。
 * @property undulation 线脚起伏归一值，钳到 [0, 1]（判据③）。
 * @property dull 波深不足阈值时判呆板（判据④）。
 */
data class NebuleState(
    val spec: NebuleSpec,
    val undulation: Float,
    val dull: Boolean,
)

/** 事件封闭集合：波形线发动作，波线规则收口在 [ShelfnebuleHost]。 */
sealed interface ShelfnebuleEvent {

    /** 设波齿数；越界钳到 [6, 60]，同齿同深幂等（判据①⑤）。 */
    data class SetTeeth(val n: Int) : ShelfnebuleEvent

    /** 设波深（毫米）；越界钳到 [0, 12]，同深同齿幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : ShelfnebuleEvent

    /** 复位到未设波齿态；累计统计不清零。 */
    data object Reset : ShelfnebuleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 呆板 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfnebuleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 波齿数或波深越界被钳回。 */
    CLAMPED,

    /** 波深不足阈值，线脚判呆板。 */
    DULL,

    /** 连续同齿同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dull）/ Empty（未设波齿）/ Failed。 */
enum class ShelfnebuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
