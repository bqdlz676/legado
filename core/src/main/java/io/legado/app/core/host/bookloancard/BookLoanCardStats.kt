package io.legado.app.core.host.bookloancard

/**
 * 借书卡片状态机只读累计统计：事件总数、被拒数、脏数据数、同键归一数、
 * 借阅人兜底数、当前逾期在册数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（键不存在 / 已归还）
 * @param dropped 脏数据记录数（dueMs 早于 outMs）
 * @param overwrite 同 bookKey 多条记录的归一次数
 * @param filled 借阅人空白被兜底为「未登记」的次数
 * @param overdue 当前仍在借且已逾期的在册记录数
 */
data class BookLoanCardStats(
    val events: Long,
    val rejected: Long,
    val dropped: Long,
    val overwrite: Long,
    val filled: Long,
    val overdue: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: BookLoanCardStats = BookLoanCardStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "dropped" to dropped.toInt(),
        "overwrite" to overwrite.toInt(),
        "filled" to filled.toInt(),
        "overdue" to overdue.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class BookLoanCardStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var dropped = 0L
    private var overwrite = 0L
    private var filled = 0L
    private var overdue = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 累计一批脏数据记录。 */
    fun addDropped(count: Long) {
        dropped += count
    }

    /** 累计一批同键归一。 */
    fun addOverwrite(count: Long) {
        overwrite += count
    }

    /** 累计一批借阅人兜底。 */
    fun addFilled(count: Long) {
        filled += count
    }

    /** 覆写当前逾期在册数（派生口径，不是累计递增）。 */
    fun setOverdue(count: Long) {
        overdue = count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BookLoanCardStats =
        BookLoanCardStats(events, rejected, dropped, overwrite, filled, overdue)
}
