package io.legado.app.core.host.readingpergola

/**
 * 庭院阅读藤架纯数据模型（为什么这样做：把藤架架高与藤蔓覆盖折算的遮阴度、是否过暗
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 藤架规格（不可变，外部只读）。
 *
 * @property pergolaHeightDp 架高（dp），钳到 [220, 500]，越界计 clamped（判据①）。
 * @property vineCover 藤蔓覆盖度 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class PergolaSpec(
    val pergolaHeightDp: Float,
    val vineCover: Float,
)

/**
 * 藤架状态快照（不可变，外部只读）。
 *
 * @property spec 当前藤架规格。
 * @property shade 遮阴度 = min(1, 藤蔓 × (1 − (架高−220)/280 × 0.3))，钳到 [0, 1]（判据③）。
 * @property tooDark 遮阴度 > 0.85 时为 true，计 tooDark（判据④）。
 */
data class PergolaState(
    val spec: PergolaSpec,
    val shade: Float,
    val tooDark: Boolean,
)

/** 事件封闭集合：排版侧发动作，架高 / 藤蔓钳制与过暗判定规则收口在 [ReadingpergolaHost]。 */
sealed interface ReadingpergolaEvent {

    /** 设架高（dp）；钳到 [220, 500]，越界计 clamped（判据①）。 */
    data class SetHeight(val h: Float) : ReadingpergolaEvent

    /** 设藤蔓覆盖度 [0, 1]；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetVine(val v: Float) : ReadingpergolaEvent

    /** 复位到未设架高态；累计统计不清零。 */
    data object Reset : ReadingpergolaEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 藤架过暗 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ReadingpergolaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 架高或藤蔓越界被钳回区间。 */
    CLAMPED,

    /** 遮阴度超限，读书位过暗。 */
    TOODARK,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / tooDark）/ Empty（未设架高）/ Failed。 */
enum class ReadingpergolaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
