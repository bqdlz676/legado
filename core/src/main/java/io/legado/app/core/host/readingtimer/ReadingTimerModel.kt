package io.legado.app.core.host.readingtimer

/**
 * 阅读计时状态机模型（包 B）。
 *
 * 解决什么：统计读者在阅读页停留的时长，前台累计、后台暂停，按自然周（周一 00:00 为界）
 * 归组入账；单次开口段有 4 小时封顶，过短的片段不计入。本件不读系统时钟，所有时间戳
 * 都由外部事件携带（atMs，epoch 毫秒），纯 JVM 纯数据，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 前台累计、后台暂停（判据①）；
 * - 自然周归组，跨周片段按周一切日切开分别入账（判据②，固定时间戳计算）；
 * - 单次会话上限 [SESSION_CAP_MS]，超出部分计 capped（判据③）；
 * - 单段不足 [SEGMENT_MIN_MS] 不入账，计 dropped（判据④）；
 * - [Tick] 不改状态、只回报已累计值，幂等（判据⑤）；
 * - 宿主四态：Ready / Degraded（有段被丢弃）/ Empty（未开始）/ Failed（判据⑥）。
 */

/**
 * 计时状态快照（不可变，外部只读）。
 *
 * @property sessionStartMs 当前开口段起点；null 表示后台 / 未开始。
 * @property accumulatedMs 已入账累计时长（毫秒）。
 * @property weekKey 当前归属自然周键（周一日期序号字符串）。
 * @property foreground 是否处于前台。
 */
data class TimerState(
    val sessionStartMs: Long?,
    val accumulatedMs: Long,
    val weekKey: String,
    val foreground: Boolean,
) {

    companion object {
        /** 空快照：未开始、无累计、后台。 */
        val Empty: TimerState = TimerState(
            sessionStartMs = null,
            accumulatedMs = 0L,
            weekKey = "",
            foreground = false,
        )
    }
}

/** 计时事件封闭集合：迁移规则收口在 [ReadingTimerHost]。 */
sealed interface TimerEvent {

    /** 进入阅读页前台；携带当前 epoch 毫秒。 */
    data class Foreground(val atMs: Long) : TimerEvent

    /** 退到后台；携带当前 epoch 毫秒，开口段在此结算。 */
    data class Background(val atMs: Long) : TimerEvent

    /** 心跳上报；不改状态，只回报已累计值，幂等。 */
    data class Tick(val atMs: Long) : TimerEvent

    /** 强制收口当前开口段（不关闭前台），按最近一次事件时间结算。 */
    data object Flush : TimerEvent
}

/**
 * 宿主显式状态。
 * [Ready] 正常计时；[Degraded] 存在被丢弃的过短片段；[Empty] 尚未开始；[Failed] 时间倒流 / 非法输入。
 */
enum class TimerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class TimerMark {
    PLAIN,
    DROPPED,
    CAPPED,
    REJECTED,
    INVALID,
}

/** 单次会话封顶：4 小时 = 14_400_000 毫秒。 */
const val SESSION_CAP_MS: Long = 14_400_000L

/** 单段最低入账时长：30 秒 = 30_000 毫秒。 */
const val SEGMENT_MIN_MS: Long = 30_000L

/** 一天的毫秒数。 */
internal const val DAY_MS: Long = 86_400_000L
