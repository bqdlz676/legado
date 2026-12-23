package io.legado.app.core.host.inkmalachite

/**
 * 石绿墨纯数据模型（为什么这样做：把孔雀石用量与胶质比折算的石绿层次、返黄状态收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石绿规格（不可变，外部只读）。
 *
 * @property malachiteG 孔雀石量（g），钳到 [0, 90]，越界计 clamped（判据①）。
 * @property glueRatio 胶质比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class MalachiteSpec(
    val malachiteG: Float,
    val glueRatio: Float,
)

/**
 * 石绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前石绿规格。
 * @property greenness 石绿层次 = min(1, 石量/90×0.6 + 胶质比×0.4)，钳到 [0, 1]（判据③）。
 * @property yellowed 胶质比 < 0.2 时为 true，计 yellowed（判据④）。
 */
data class MalachiteState(
    val spec: MalachiteSpec,
    val greenness: Float,
    val yellowed: Boolean,
)

/** 事件封闭集合：排版侧发动作，石量 / 胶质比钳制与返黄判定规则收口在 [InkmalachiteHost]。 */
sealed interface InkmalachiteEvent {

    /** 设孔雀石量（g）；钳到 [0, 90]，越界计 clamped（判据①⑤）。 */
    data class SetStone(val g: Float) : InkmalachiteEvent

    /** 设胶质比；钳到 [0, 1]，越界计 clamped（判据②⑤）。 */
    data class SetGlue(val r: Float) : InkmalachiteEvent

    /** 复位到未设石量态；累计统计不清零。 */
    data object Reset : InkmalachiteEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 石绿返黄 / 空态或 Failed 拒入 / 非有限输入 / 重复幂等。 */
enum class InkmalachiteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石量或胶质比越界被钳回。 */
    CLAMPED,

    /** 胶质比低于返黄闸门，墨色返黄。 */
    YELLOWED,

    /** 连续同石量同胶质，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / yellowed）/ Empty（未设石量）/ Failed。 */
enum class InkmalachiteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
