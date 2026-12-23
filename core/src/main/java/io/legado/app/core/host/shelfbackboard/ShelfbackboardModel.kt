package io.legado.app.core.host.shelfbackboard

/**
 * 书架背板纯数据模型（为什么这样做：把背板厚与柜体宽收口成不可变快照，刚度指数折算与
 * 中撑判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 书架背板规格（不可变，外部只读）。
 *
 * @property thicknessMm 背板厚度（毫米），钳到 [3,25]，越界计 clamped（判据①）。
 * @property cabinetWidthMm 柜体宽度（毫米），钳到 [300,2400]，越界计 clamped（判据②）。
 */
data class BackboardSpec(
    val thicknessMm: Float,
    val cabinetWidthMm: Float,
)

/**
 * 书架背板状态快照（不可变，外部只读）。
 *
 * @property spec 当前背板厚与柜体宽；未设板厚时为 Empty（判据⑥）。
 * @property rigidity 刚度指数 = min(1, 厚/25 × 0.7 + (1 - 宽/2400) × 0.3)，钳到 [0,1]（判据③）。
 * @property needsMidBrace 是否需中撑；rigidity < 0.4 时为 true（判据④）。
 */
data class BackboardState(
    val spec: BackboardSpec,
    val rigidity: Float,
    val needsMidBrace: Boolean,
)

/** 事件封闭集合：设板厚 / 设柜宽 / 复位；钳制、中撑与幂等规则收口在 [ShelfbackboardHost]。 */
sealed interface ShelfbackboardEvent {

    /** 设背板厚度（毫米）；越界钳到 [3,25]，计 clamped（判据①）。 */
    data class SetThickness(val t: Float) : ShelfbackboardEvent

    /** 设柜体宽度（毫米）；越界钳到 [300,2400]，计 clamped（判据②）。 */
    data class SetWidth(val w: Float) : ShelfbackboardEvent

    /** 复位到未设板厚态；累计统计不清零。 */
    data object Reset : ShelfbackboardEvent
}

/** 本包内收口标记：常规接受 / 板厚或柜宽钳制 / 需中撑 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfbackboardMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板厚或柜宽越界被钳回。 */
    CLAMPED,

    /** 触发中撑判定（rigidity < 0.4）。 */
    MID_BRACE,

    /** 连续相同 (thicknessMm, cabinetWidthMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / midBrace）/ Empty（未设板厚）/ Failed。 */
enum class ShelfbackboardStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
