package io.legado.app.core.host.readinglintel

/**
 * 阅读门楣纯数据模型（为什么这样做：把楣高与书高收口成不可变快照，净空与调整
 * 判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 门楣规格（不可变，外部只读）。
 *
 * @property lintelHeightDp 楣高（dp），钳到 [120,400]，越界计 clamped（判据①）。
 * @property bookHeightDp 书高（dp），钳到 [60,320]，越界计 clamped（判据②）。
 */
data class LintelSpec(
    val lintelHeightDp: Float,
    val bookHeightDp: Float,
)

/**
 * 门楣状态快照（不可变，外部只读）。
 *
 * @property spec 当前楣高与书高；未设楣高时为 Empty（判据⑥）。
 * @property clearance 净空 = (楣高-书高)/楣高，钳到 [0,1]，负数钳 0（判据③）。
 * @property adjust 是否需调整；clearance < 0.2 时为 true（判据④）。
 */
data class LintelState(
    val spec: LintelSpec,
    val clearance: Float,
    val adjust: Boolean,
)

/** 事件封闭集合：设楣高 / 设书高 / 复位；钳制、调整与幂等规则收口在 [ReadinglintelHost]。 */
sealed interface ReadinglintelEvent {

    /** 设楣高（dp）；越界钳到 [120,400]，计 clamped（判据①）。 */
    data class SetLintel(val h: Float) : ReadinglintelEvent

    /** 设书高（dp）；越界钳到 [60,320]，计 clamped（判据②）。 */
    data class SetBook(val h: Float) : ReadinglintelEvent

    /** 复位到未设楣高态；累计统计不清零。 */
    data object Reset : ReadinglintelEvent
}

/** 本包内收口标记：常规接受 / 楣高或书高钳制 / 需调整触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadinglintelMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 楣高或书高越界被钳回。 */
    CLAMPED,

    /** 触发调整判定（clearance < 0.2）。 */
    ADJUST,

    /** 连续相同 (lintelHeightDp, bookHeightDp)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / adjust）/ Empty（未设楣高）/ Failed。 */
enum class ReadinglintelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
