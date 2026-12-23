package io.legado.app.core.host.inklacquer

/**
 * 墨漆面纯数据模型（为什么这样做：把涂层数与水磨次数收口成不可变快照，面光与再磨
 * 判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 漆面规格（不可变，外部只读）。
 *
 * @property coatCount 涂层数，钳到 [0,9]，越界计 clamped（判据①）。
 * @property polishTurns 水磨次数，钳到 [0,200]，越界计 clamped（判据②）。
 */
data class LacquerSpec(
    val coatCount: Int,
    val polishTurns: Int,
)

/**
 * 漆面状态快照（不可变，外部只读）。
 *
 * @property spec 当前涂层数与水磨次数；未设涂层时为 Empty（判据⑥）。
 * @property sheen 面光 = min(1, 涂层×0.12 + 水磨/200×0.4)，钳到 [0,1]（判据③）。
 * @property polishAgain 是否需再磨；涂层 >0 且 sheen < 0.75 时为 true（判据④）。
 */
data class LacquerState(
    val spec: LacquerSpec,
    val sheen: Float,
    val polishAgain: Boolean,
)

/** 事件封闭集合：设涂层 / 设水磨 / 复位；钳制、再磨与幂等规则收口在 [InklacquerHost]。 */
sealed interface InklacquerEvent {

    /** 设涂层数；越界钳到 [0,9]，计 clamped（判据①）。 */
    data class SetCoat(val n: Int) : InklacquerEvent

    /** 设水磨次数；越界钳到 [0,200]，计 clamped（判据②）。 */
    data class SetPolish(val n: Int) : InklacquerEvent

    /** 复位到未设涂层态；累计统计不清零。 */
    data object Reset : InklacquerEvent
}

/** 本包内收口标记：常规接受 / 涂层或水磨钳制 / 再磨触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InklacquerMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 涂层数或水磨次数越界被钳回。 */
    CLAMPED,

    /** 触发再磨判定（sheen < 0.75）。 */
    POLISH_AGAIN,

    /** 连续相同 (coatCount, polishTurns)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法导致状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / polishAgain）/ Empty（未设涂层）/ Failed。 */
enum class InklacquerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
