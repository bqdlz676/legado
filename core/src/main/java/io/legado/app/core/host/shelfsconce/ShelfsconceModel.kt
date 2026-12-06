package io.legado.app.core.host.shelfsconce

/**
 * 书架壁灯座纯数据模型（为什么这样做：把灯数与被照书数收口成不可变快照，照明覆盖与
 * 补灯判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 壁灯座规格（不可变，外部只读）。
 *
 * @property lampCount 灯数，钳到 [0,12]，越界计 clamped（判据①）。
 * @property bookCount 被照书数，钳到 [0,300]，越界计 clamped（判据②）。
 */
data class SconceSpec(
    val lampCount: Int,
    val bookCount: Int,
)

/**
 * 壁灯座状态快照（不可变，外部只读）。
 *
 * @property spec 当前灯数与书数；未设灯数时为 Empty（判据⑥）。
 * @property coverage 照明覆盖：书数为 0 记满覆盖；否则 min(1, 灯数×25/书数)，钳到 [0,1]（判据③）。
 * @property needMore 是否需补灯；书数 >0 且 coverage < 0.5 时为 true（判据④）。
 */
data class SconceState(
    val spec: SconceSpec,
    val coverage: Float,
    val needMore: Boolean,
)

/** 事件封闭集合：设灯数 / 设书数 / 复位；钳制、补灯与幂等规则收口在 [ShelfsconceHost]。 */
sealed interface ShelfsconceEvent {

    /** 设灯数；越界钳到 [0,12]，计 clamped（判据①）。 */
    data class SetLamp(val n: Int) : ShelfsconceEvent

    /** 设被照书数；越界钳到 [0,300]，计 clamped（判据②）。 */
    data class SetBook(val n: Int) : ShelfsconceEvent

    /** 复位到未设灯数态；累计统计不清零。 */
    data object Reset : ShelfsconceEvent
}

/** 本包内收口标记：常规接受 / 灯数或书数钳制 / 补灯触发 / 无书满覆盖 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfsconceMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 灯数或书数越界被钳回。 */
    CLAMPED,

    /** 触发补灯判定（coverage < 0.5）。 */
    NEED_MORE,

    /** 书数为 0，无需照明，记满覆盖。 */
    FULL_COVER,

    /** 连续相同 (lampCount, bookCount)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法导致状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / needMore）/ Empty（未设灯数）/ Failed。 */
enum class ShelfsconceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
