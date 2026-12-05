package io.legado.app.core.host.shelfcorner

/**
 * 书架角托纯数据模型（为什么这样做：把格宽与书本数归一后的角部应力、加固撑判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 角托规格（不可变，外部只读）。
 *
 * @property shelfWidthDp 格宽 dp，钳到 [200, 1000]（判据①）。
 * @property bookCount 格内书本数，负值钳到 0（判据②）。
 */
data class CornerSpec(
    val shelfWidthDp: Float,
    val bookCount: Int,
)

/**
 * 角托状态快照（不可变，外部只读）。
 *
 * @property spec 当前角托规格；无格宽信息时格宽取下限、书本数 0（判据⑥ Empty）。
 * @property stress 角部应力归一值，钳到 [0, 1]（判据③）。
 * @property braced 是否已加加固撑；应力 > 0.8 为 true（判据④）。
 */
data class CornerState(
    val spec: CornerSpec,
    val stress: Float,
    val braced: Boolean,
)

/** 事件封闭集合：书架侧发动作，角托规则收口在 [ShelfcornerHost]。 */
sealed interface ShelfcornerEvent {

    /** 设格宽；越界钳到 [200, 1000]，连续同宽同书数幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfcornerEvent

    /** 设格内书本数；负值钳到 0，连续同宽同书数幂等（判据②⑤）。 */
    data class DataReady(val count: Int) : ShelfcornerEvent

    /** 复位到无格宽态；累计统计不清零。 */
    data object Reset : ShelfcornerEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需加固撑 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfcornerMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格宽或书本数越界被钳回。 */
    CLAMPED,

    /** 应力超阈值，已加加固撑。 */
    BRACED,

    /** 连续同宽同书数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / braced）/ Empty（未设格宽）/ Failed。 */
enum class ShelfcornerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
