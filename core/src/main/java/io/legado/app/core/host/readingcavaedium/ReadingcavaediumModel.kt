package io.legado.app.core.host.readingcavaedium

/**
 * 中庭式厅（cavaedium）纯数据模型（为什么这样做：把院宽、顶棚率与折算出的明亮度 / 是否返潮
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 中庭厅规格（不可变，外部只读）。
 *
 * @property courtMm 院宽（毫米），钳到 [1000, 7000]，越界计 clamped（判据①）。
 * @property roofPct 顶棚率（百分比），钳到 [0, 100]，越界计 clamped（判据②）。
 */
data class CavaediumSpec(
    val courtMm: Int,
    val roofPct: Int,
)

/**
 * 中庭厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property brightness 明亮度 = 院宽/7000×0.5 + (100−顶棚率)/100×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property damp 是否返潮；顶棚率 > 70 时 damp=true，计 damp（判据④）。
 */
data class CavaediumState(
    val spec: CavaediumSpec,
    val brightness: Float,
    val damp: Boolean,
)

/** 事件封闭集合：中庭厅侧发动作，钳制、返潮与幂等校验规则收口在 [ReadingcavaediumHost]。 */
sealed interface ReadingcavaediumEvent {

    /** 设院宽（毫米）；钳到 [1000, 7000]，越界计 clamped（判据①）。 */
    data class SetCourt(val mm: Int) : ReadingcavaediumEvent

    /** 设顶棚率（百分比）；钳到 [0, 100]，越界计 clamped（判据②）。 */
    data class SetRoof(val pct: Int) : ReadingcavaediumEvent

    /** 复位到未设院宽态；累计统计不清零。 */
    data object Reset : ReadingcavaediumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 返潮 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingcavaediumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 院宽或顶棚率越界被钳回区间。 */
    CLAMPED,

    /** 顶棚率 > 70，中庭采光不足返潮。 */
    DAMP,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设院宽 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设院宽）/ Failed。 */
enum class ReadingcavaediumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
