package io.legado.app.core.host.hitlist

/**
 * 命中清单归属聚合只读累计统计：事件总数、被拒数、重建轮次、条目数、已读条目数、未归属条数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（非法段界 / 非法段号 / 越界标记）
 * @param built 完成一次归属重建的轮次
 * @param entries 累计归属条目数
 * @param readEntries 累计已读条目数
 * @param unassigned 累计未归属命中条数
 */
data class HitlistStats(
    val events: Long,
    val rejected: Long,
    val built: Long,
    val entries: Long,
    val readEntries: Long,
    val unassigned: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: HitlistStats = HitlistStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "built" to built.toInt(),
        "entries" to entries.toInt(),
        "readEntries" to readEntries.toInt(),
        "unassigned" to unassigned.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class HitlistStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var built = 0L
    private var entries = 0L
    private var readEntries = 0L
    private var unassigned = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一轮归属重建。 */
    fun recordBuilt() {
        built++
    }

    /** 累加本轮归属条目数。 */
    fun recordEntries(count: Int) {
        entries += count
    }

    /** 累加本轮已读条目数。 */
    fun recordReadEntries(count: Int) {
        readEntries += count
    }

    /** 累加本轮未归属条数。 */
    fun recordUnassigned(count: Int) {
        unassigned += count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HitlistStats =
        HitlistStats(events, rejected, built, entries, readEntries, unassigned)
}
