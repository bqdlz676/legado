package io.legado.app.core.host.locktimeout

/**
 * 锁定时效判定层契约（纯 JVM，时间一律 nowMs: Long 入参，不取系统时钟）。
 * 本包只算是否需要重锁与剩余宽限秒数，不持有 UI / 平台类型，包间互不 import。
 */

/** 时效结论原因码：未活动 / 宽限内 / 已重锁 / 后台重锁 / 时钟回拨。 */
enum class TimeoutReason {
    /** 宽限内且余量充足。 */
    OK,

    /** 宽限内但余量偏低，临近锁定。 */
    PENDING,

    /** 前台停留超出宽限，需要重锁。 */
    LOCKED,

    /** 后台停留超出后台宽限，需要重锁。 */
    BACKGROUND_LOCK,

    /** 尚无活动时刻，无法起算。 */
    NO_ACTIVITY,

    /** 当前时刻早于上次活动时刻，时钟回拨。 */
    CLOCK_SKEW,
}

/**
 * 时效快照（不可变，外部只读）。
 *
 * @property locked 是否需要重锁。
 * @property remainingGraceSec 剩余宽限秒数，已重锁或无活动为 0。
 * @property inBackground 当前是否处于后台。
 * @property lastActivityMs 上次活动时刻毫秒戳；无活动为 -1。
 * @property reason 最近一次结论原因码。
 * @property tickCount 累计时效评估次数。
 */
data class TimeoutState(
    val locked: Boolean,
    val remainingGraceSec: Long,
    val inBackground: Boolean,
    val lastActivityMs: Long,
    val reason: TimeoutReason,
    val tickCount: Int,
)

/** 事件封闭集合：上报活动、前后台切换、轮询评估、立即重锁、复位。 */
sealed interface LocktimeoutEvent {
    /** 上报一次用户活动，刷新活动时刻并解除锁定。 */
    data class Activity(val nowMs: Long) : LocktimeoutEvent

    /** 切到前台：沿用前台宽限重新起算余量。 */
    data class SwitchForeground(val nowMs: Long) : LocktimeoutEvent

    /** 切到后台：改用更短的后台宽限起算。 */
    data class SwitchBackground(val nowMs: Long) : LocktimeoutEvent

    /** 不改变活动时刻，仅按当前时刻评估一次时效。 */
    data class Poll(val nowMs: Long) : LocktimeoutEvent

    /** 立即置为重锁态。 */
    data class RelockNow(val nowMs: Long) : LocktimeoutEvent

    /** 复位到无活动态。 */
    data object Reset : LocktimeoutEvent
}

/** 处置标记：常规通过 / 拒绝 / 降级(临近或已锁) / 非法(时钟回拨)。 */
enum class LocktimeoutMark {
    PLAIN,
    REJECTED,
    DEGRADED,
    INVALID,
}

/** 宿主四态：Ready / Degraded(临近或已锁) / Empty(无活动) / Failed(时钟回拨)。 */
enum class LocktimeoutStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
