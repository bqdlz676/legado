package io.legado.app.ui.main.search

/**
 * 落文 · 2 秒分级软窗口（纯 JVM 协作者，可单测）
 *
 * 口径：检索发起起算 [SearchTokens.SEARCH_SOFT_WINDOW_MS] 软窗口；窗口内到达的源进快档，
 * 窗口关闭后到达的源记迟达。窗口定时器独立于结果到达（不由首批结果触发），
 * 只负责分级与收口标记，不取消任何在途源；未回源源继续跑到模型层 30s 超时兜底。
 */
internal class SearchSoftWindow {

    private var startAt = 0L
    private var closed = false

    /** 新一轮检索：记零点，开窗。 */
    fun markStart(now: Long) {
        startAt = now
        closed = false
    }

    /** 定时器到点收口：标记窗口已关闭；重复调用幂等。 */
    fun close() {
        closed = true
    }

    /** 窗口是否已收口。 */
    fun isClosed(): Boolean = closed

    /** 距零点流逝毫秒数（负值夹 0）。 */
    fun elapsedMs(now: Long): Long = (now - startAt).coerceAtLeast(0)

    /** 当前是否仍在软窗口内（未收口且未超窗）。 */
    fun isWithinWindow(now: Long): Boolean =
        !closed && elapsedMs(now) <= SearchTokens.SEARCH_SOFT_WINDOW_MS
}
