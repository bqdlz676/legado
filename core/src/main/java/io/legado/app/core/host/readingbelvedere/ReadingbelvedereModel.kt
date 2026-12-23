package io.legado.app.core.host.readingbelvedere

/**
 * 阅读望楼纯数据模型（为什么这样做：把楼高与窗比折算的视野开阔度、是否眩晕收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 望楼规格（不可变，外部只读）。
 *
 * @property towerHeightDp 楼高 dp，钳到 [600, 2000]，越界计 clamped（判据①）。
 * @property windowRatio 窗比 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class BelvedereSpec(
    val towerHeightDp: Float,
    val windowRatio: Float,
)

/**
 * 望楼状态快照（不可变，外部只读）。
 *
 * @property spec 当前望楼规格；未设楼高时两维取下限（判据⑥ Empty）。
 * @property vista 视野开阔度归一值，钳到 [0, 1]（判据③）。
 * @property dizzy 楼高 > 1600 且窗比 > 0.8 时为 true，计 dizzy（判据④）。
 */
data class BelvedereState(
    val spec: BelvedereSpec,
    val vista: Float,
    val dizzy: Boolean,
)

/** 事件封闭集合：排版侧发动作，楼高 / 窗比钳制与眩晕判定规则收口在 [ReadingbelvedereHost]。 */
sealed interface ReadingbelvedereEvent {

    /** 设楼高 dp；钳到 [600, 2000]，同高同窗幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ReadingbelvedereEvent

    /** 设窗比 [0, 1]；钳到 [0, 1]，同高同窗幂等（判据②⑤）。 */
    data class SetWindow(val r: Float) : ReadingbelvedereEvent

    /** 复位到未设楼高态；累计统计不清零。 */
    data object Reset : ReadingbelvedereEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩晕 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingbelvedereMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 楼高或窗比越界被钳回。 */
    CLAMPED,

    /** 高楼大窗，视野眩晕。 */
    DIZZY,

    /** 连续同高同窗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dizzy）/ Empty（未设楼高）/ Failed。 */
enum class ReadingbelvedereStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
