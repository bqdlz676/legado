package io.legado.app.core.reading.session

/**
 * 阅读时长时间线：按入参时间戳累计有效阅读时长，空闲超过窗口不计入。
 *
 * 〔为什么不读系统钟〕时长统计必须可离线、可重放、可在测试里固定时间戳断言；内部
 * 取钟会让同一份阅读行为在不同时刻测出不同时长，也无法做历史回放。故所有时间都由
 * `nowMs: Long` 入参传入，本层不引时钟库、不碰系统时间。
 *
 * 〔空闲口径〕相邻两次上报间隔落在 `1..windowMs` 记为连续阅读，计入时长；间隔超过
 * 窗口（切后台、放下手机）视为离席，这段空档不计；间隔非正（时钟回拨 / 重复上报）
 * 同样忽略，不产生负时长。累计值只增，当前未结算的一段在 [readingMs] 里按窗口兜底。
 *
 * @param windowMs 空闲判定窗口（毫秒）；默认 15 分钟；非正记 0，即空档一律不计
 */
class SessionTimeline(windowMs: Long = 15 * 60 * 1000L) {

    private val windowMs: Long = windowMs.coerceAtLeast(0)

    /** 上一次上报时间戳；null 表示本会话还没上过报。 */
    private var lastMark: Long? = null

    /** 已结算的有效阅读时长（毫秒）。 */
    private var accruedMs: Long = 0L

    /** 本会话碰过的章号集合，用于统计触达章节数。 */
    private val touchedChapters: MutableSet<Int> = mutableSetOf()

    /**
     * 上报一次阅读活动。
     *
     * @param nowMs 当前时间戳（毫秒），由上层传入
     * @param chapterIndex 当前所在章号
     */
    fun mark(nowMs: Long, chapterIndex: Int) {
        val last = lastMark
        if (last != null) {
            val gap = nowMs - last
            if (gap in 1..windowMs) accruedMs += gap
        }
        lastMark = nowMs
        touchedChapters.add(chapterIndex)
    }

    /**
     * 截至 [nowMs] 的有效阅读时长（毫秒）：已结算段 + 当前未结算段。
     *
     * 当前段若距上次上报仍在窗口内，按一次实际间隔计入；超窗口则只取已结算段，
     * 离席之后的挂钟时间不算阅读。
     */
    fun readingMs(nowMs: Long): Long {
        val last = lastMark ?: return 0L
        val gap = nowMs - last
        val currentSegment = if (gap in 1..windowMs) gap else 0L
        return accruedMs + currentSegment
    }

    /** 本会话触达过的不同章号数量；未上报过为 0。 */
    fun chaptersTouched(): Int = touchedChapters.size
}
