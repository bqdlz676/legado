package io.legado.app.core.host.readingxystus

/**
 * 林荫廊（xystus）纯数据模型（为什么这样做：把廊长与树数折算的静气度 / 是否光秃收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 林荫廊规格（不可变，外部只读）。
 *
 * @property lengthMm 廊长（毫米），钳到 [800, 6000]，越界计 clamped（判据①）。
 * @property trees 树数，钳到 [0, 20]，越界计 clamped（判据②）。
 */
data class XystusSpec(
    val lengthMm: Int,
    val trees: Int,
)

/**
 * 林荫廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property calm 静气度 = 廊长/6000×0.45 + 树数/20×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property bare 是否光秃；树数 < 3 时 bare=true，计 bare（判据④）。
 */
data class XystusState(
    val spec: XystusSpec,
    val calm: Float,
    val bare: Boolean,
)

/** 事件封闭集合：林荫廊侧发动作，钳制、光秃与幂等校验规则收口在 [ReadingxystusHost]。 */
sealed interface XystusEvent {

    /** 设廊长（毫米）；钳到 [800, 6000]，越界计 clamped（判据①）。 */
    data class SetLength(val mm: Int) : XystusEvent

    /** 设树数；钳到 [0, 20]，越界计 clamped（判据②）。 */
    data class SetTrees(val n: Int) : XystusEvent

    /** 复位到未设廊长态；累计统计不清零。 */
    data object Reset : XystusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 光秃 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingxystusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊长或树数越界被钳回区间。 */
    CLAMPED,

    /** 树数 < 3，林荫廊光秃。 */
    BARE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设廊长 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参全 Int，此分支不可达，仅保留枚举收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bare）/ Empty（未设廊长）/ Failed。 */
enum class ReadingxystusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
