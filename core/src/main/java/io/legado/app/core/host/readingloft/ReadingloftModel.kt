package io.legado.app.core.host.readingloft

/**
 * 阅读阁楼纯数据模型（为什么这样做：把阁楼净高与斜顶角折算成起身余量与是否碰头的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阁楼规格（不可变，外部只读）。
 *
 * @property clearHeightMm 阁楼净高（mm），钳到 [1200, 2600]（判据①）。
 * @property slopeDeg 斜顶角（度），钳到 [0, 60]（判据②）。
 */
data class LoftSpec(
    val clearHeightMm: Float,
    val slopeDeg: Float,
)

/**
 * 阁楼状态快照（不可变，外部只读）。
 *
 * @property spec 当前阁楼规格；未设净高时净高恒 0、斜顶角恒 0（判据⑥ Empty 口径）。
 * @property headroom 起身余量，钳到 [0, 1]（判据③）。
 * @property knocksHead 起身余量 < 0.25 判为碰头（判据④）。
 */
data class LoftState(
    val spec: LoftSpec,
    val headroom: Float,
    val knocksHead: Boolean,
)

/** 事件封闭集合：阅读阁楼发动作，净高 / 斜顶角规则收口在 [ReadingloftHost]。 */
sealed interface ReadingloftEvent {

    /** 设阁楼净高；越界钳到 [1200, 2600]，连续同高同角幂等（判据①⑤）。 */
    data class SetClearHeight(val h: Float) : ReadingloftEvent

    /** 设斜顶角；越界钳到 [0, 60]，连续同角同高幂等（判据②⑤）。 */
    data class SetSlope(val s: Float) : ReadingloftEvent

    /** 复位到未设净高态；累计统计不清零。 */
    data object Reset : ReadingloftEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 碰头 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingloftMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 净高或斜顶角越界被钳回区间。 */
    CLAMPED,

    /** 起身余量 < 0.25，判为碰头。 */
    KNOCKS_HEAD,

    /** 连续同高同角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / knocksHead）/ Empty（未设净高）/ Failed。 */
enum class ReadingloftStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
