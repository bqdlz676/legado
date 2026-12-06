package io.legado.app.core.host.readingsession

/**
 * 阅读会话状态机模型（包 B · readingsession）。
 *
 * 解决什么：按书归集读者的在屏时长与翻页次数，开口段可暂停 / 恢复，跨会话连续累计；
 * 本件不读系统时钟，所有时间戳都由外部事件携带（atMs，epoch 毫秒），纯 JVM 纯数据，可离线单测。
 *
 * 判据对齐：
 * - [SessionEvent.Begin] 已有开口会话时先结算旧会话再开新会话，计 rolled（判据①）；
 * - [SessionEvent.TurnPage] 在 paused 或未开始时被拒，计 rejected（判据②）；
 * - [SessionEvent.Pause] 把开口段累进 activeMs；[SessionEvent.Resume] 重置计时起点；
 *   paused 态重复 Pause 幂等（判据③）；
 * - [SessionEvent.End] 结算并清 bookId，返回本次会话时长；无会话返回 0 且计 rejected（判据④）；
 * - activeMs 不得为负；atMs 回退按 0 计并计 invalid（判据⑤）；
 * - 宿主四态 Ready / Degraded(有 invalid/rolled) / Empty(无会话) / Failed（判据⑥）。
 */

/**
 * 阅读会话快照（不可变，外部只读）。
 *
 * @property bookId 当前开口会话所属书号；null 表示无会话。
 * @property startMs 本次会话开口时间（epoch 毫秒）。
 * @property activeMs 累计在屏时长（毫秒，不含暂停段）。
 * @property pagesTurned 本次会话内翻页次数。
 * @property paused 当前是否处于暂停态。
 */
data class SessionState(
    val bookId: String?,
    val startMs: Long,
    val activeMs: Long,
    val pagesTurned: Int,
    val paused: Boolean,
) {

    companion object {
        /** 空快照：无会话、零时长、零翻页、未暂停。 */
        val Empty: SessionState = SessionState(
            bookId = null,
            startMs = 0L,
            activeMs = 0L,
            pagesTurned = 0,
            paused = false,
        )
    }
}

/** 阅读会话事件封闭集合：迁移规则收口在 [ReadingSessionHost]。 */
sealed interface SessionEvent {

    /** 开口新会话；已有开口会话时先结算旧会话（判据①）。 */
    data class Begin(val bookId: String?, val atMs: Long) : SessionEvent

    /** 翻一页；paused 或未开始时被拒（判据②）。 */
    data object TurnPage : SessionEvent

    /** 暂停：把开口段累进 activeMs；paused 态重复调用幂等（判据③）。 */
    data class Pause(val atMs: Long) : SessionEvent

    /** 恢复：重置计时起点，退出暂停态（判据③）。 */
    data class Resume(val atMs: Long) : SessionEvent

    /** 结算并关闭会话，清 bookId；返回本次会话时长（判据④）。 */
    data class End(val atMs: Long) : SessionEvent

    /** 全量复位：会话字段归零、回到 Empty；统计累计值不清零。 */
    data object Reset : SessionEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class SessionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 事件被拒（未开始 / 暂停态翻页、无会话 End）。 */
    REJECTED,

    /** 时间戳回退 / 负值，按 0 兜底并标记。 */
    INVALID,

    /** Begin 收口了一个旧开口会话。 */
    ROLLED,
}

/**
 * 宿主显式状态。
 * [Ready] 正常记账；[Degraded] 出现过 invalid 或 rolled；[Empty] 无开口会话；[Failed] 收到负时间戳。
 */
enum class SessionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
