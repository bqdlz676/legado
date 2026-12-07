package io.legado.app.core.host.searchshelf

/**
 * 归架状态机只读累计统计：事件总数、被拒数、在架条数、待导入条数、重复入架条数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（列数非正、布局缺失等）
 * @param mounted 对账后已在架的命中条数
 * @param pendingImport 对账后需先导入的命中条数
 * @param duplicatePlacements 入架清单中重复 bookId 条数
 */
data class SearchshelfStats(
    val events: Long,
    val rejected: Long,
    val mounted: Long,
    val pendingImport: Long,
    val duplicatePlacements: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SearchshelfStats = SearchshelfStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "mounted" to mounted.toInt(),
        "pendingImport" to pendingImport.toInt(),
        "duplicatePlacements" to duplicatePlacements.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchshelfStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var mounted = 0L
    private var pendingImport = 0L
    private var duplicatePlacements = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一条已在架命中。 */
    fun recordMounted() {
        mounted++
    }

    /** 登记一条待导入命中。 */
    fun recordPending() {
        pendingImport++
    }

    /** 登记一次重复入架。 */
    fun recordDuplicate() {
        duplicatePlacements++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchshelfStats =
        SearchshelfStats(events, rejected, mounted, pendingImport, duplicatePlacements)
}
