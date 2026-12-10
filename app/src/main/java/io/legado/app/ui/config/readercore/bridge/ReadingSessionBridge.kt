package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.readingsession.ReadingSessionHost
import io.legado.app.core.host.readingsession.ReadingSessionStats
import io.legado.app.core.host.readingsession.SessionEvent
import io.legado.app.core.host.readingsession.SessionMark
import io.legado.app.core.host.readingsession.SessionStage
import io.legado.app.core.host.readingsession.SessionState

/**
 * 阅读会话 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把开口会话 / 翻页 / 暂停 / 恢复 / 结束翻译成 core [ReadingSessionHost] 事件；
 * 开口段结算、暂停态翻页驳回、时间戳回退兜底、跨会话累计口径收口在 core，本桥只回读会话快照。
 *
 * 口径：时间戳由调用方经事件携带，Host 不取系统时钟；[endSession] 返回本次会话时长（毫秒）。
 */
class ReadingSessionBridge(
    private val host: ReadingSessionHost = ReadingSessionHost(),
) {

    /** 开口新会话；已有开口会话时先结算旧会话。 */
    fun begin(bookId: String?, atMs: Long): SessionState =
        host.dispatch(SessionEvent.Begin(bookId = bookId, atMs = atMs))

    /** 翻一页；暂停态或未开始时被 core 拒绝。 */
    fun turnPage(): SessionState = host.dispatch(SessionEvent.TurnPage)

    /** 暂停：把开口段累进累计时长；重复暂停幂等。 */
    fun pause(atMs: Long): SessionState = host.dispatch(SessionEvent.Pause(atMs))

    /** 恢复：重置计时起点，退出暂停态。 */
    fun resume(atMs: Long): SessionState = host.dispatch(SessionEvent.Resume(atMs))

    /** 结算并关闭会话，清 bookId；返回本次会话时长（毫秒），无会话返回 0。 */
    fun endSession(atMs: Long): Long = host.endSession(atMs)

    /** 结算并关闭会话（事件入口）。 */
    fun end(atMs: Long): SessionState = host.dispatch(SessionEvent.End(atMs))

    /** 全量复位；统计累计值不清零。 */
    fun reset(): SessionState = host.dispatch(SessionEvent.Reset)

    /** 当前会话快照只读视图。 */
    fun state(): SessionState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): SessionStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): SessionMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ReadingSessionStats = host.stats
}
