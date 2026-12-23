package io.legado.app.core.host.shelffrieze

/**
 * 檐壁（frieze）纯数据模型（为什么这样做：把壁带高度与浮雕块数归一后的横向叙事节奏、
 * 断裂判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 檐壁规格（不可变，外部只读）。
 *
 * @property bandHeightMm 壁带高度（毫米），钳到 [40, 400]（判据①）。
 * @property reliefBlockCount 浮雕块数，钳到 [1, 24]（判据②）。
 */
data class FriezeSpec(
    val bandHeightMm: Float,
    val reliefBlockCount: Int,
)

/**
 * 檐壁状态快照（不可变，外部只读）。
 *
 * @property spec 当前檐壁规格；未设壁高时高度取下限、块数取下限（判据⑥ Empty）。
 * @property narrative 横向叙事节奏归一值，钳到 [0, 1]（判据③）。
 * @property interrupted 叙事是否断裂；钳制后块数为偶数为 true（判据④）。
 */
data class FriezeState(
    val spec: FriezeSpec,
    val narrative: Float,
    val interrupted: Boolean,
)

/** 事件封闭集合：排版侧发动作，檐壁规则收口在 [ShelffriezeHost]。 */
sealed interface ShelffriezeEvent {

    /** 设壁带高度；越界钳到 [40, 400]，同高同块幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelffriezeEvent

    /** 设浮雕块数；越界钳到 [1, 24]，同高同块幂等（判据②⑤）。 */
    data class SetBlocks(val n: Int) : ShelffriezeEvent

    /** 复位到无壁高态；累计统计不清零。 */
    data object Reset : ShelffriezeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 叙事断裂 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelffriezeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 高度或块数越界被钳回。 */
    CLAMPED,

    /** 块数为偶数，叙事断裂。 */
    INTERRUPTED,

    /** 连续同高同块，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / interrupted）/ Empty（未设壁高）/ Failed。 */
enum class ShelffriezeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
