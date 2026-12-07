package io.legado.app.core.host.settinggroup

/**
 * 分组折叠状态机只读累计统计：事件总数、被拒数、载入分组数、手动翻转次数、
 * 展开 / 折叠分组数、已归属命中数、无分组归属的孤儿命中数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改折叠规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（如翻转未知分组）
 * @param groupsLoaded 累计载入的分组条数
 * @param toggles 手动翻转分组次数
 * @param expandedGroups 当前展开分组累计计数口径
 * @param collapsedGroups 当前折叠分组累计计数口径
 * @param hitsAssigned 归属到已载入分组的命中条数
 * @param orphanHits 不属于任何已载入分组的命中条数
 */
data class SettinggroupStats(
    val events: Long,
    val rejected: Long,
    val groupsLoaded: Long,
    val toggles: Long,
    val expandedGroups: Long,
    val collapsedGroups: Long,
    val hitsAssigned: Long,
    val orphanHits: Long,
) {

    companion object {

        /** 空基线：八项计数全部归零。 */
        val Empty: SettinggroupStats = SettinggroupStats(0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "groupsLoaded" to groupsLoaded.toInt(),
        "toggles" to toggles.toInt(),
        "expandedGroups" to expandedGroups.toInt(),
        "collapsedGroups" to collapsedGroups.toInt(),
        "hitsAssigned" to hitsAssigned.toInt(),
        "orphanHits" to orphanHits.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SettinggroupStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var groupsLoaded = 0L
    private var toggles = 0L
    private var expandedGroups = 0L
    private var collapsedGroups = 0L
    private var hitsAssigned = 0L
    private var orphanHits = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一批载入分组。 */
    fun recordGroupsLoaded(count: Int) {
        groupsLoaded += count.toLong()
    }

    /** 登记一次手动翻转。 */
    fun recordToggle() {
        toggles++
    }

    /** 登记一帧展开分组数。 */
    fun recordExpanded(count: Int) {
        expandedGroups = count.toLong()
    }

    /** 登记一帧折叠分组数。 */
    fun recordCollapsed(count: Int) {
        collapsedGroups = count.toLong()
    }

    /** 登记一条归属命中。 */
    fun recordHitAssigned() {
        hitsAssigned++
    }

    /** 登记一条孤儿命中。 */
    fun recordOrphan() {
        orphanHits++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SettinggroupStats =
        SettinggroupStats(
            events,
            rejected,
            groupsLoaded,
            toggles,
            expandedGroups,
            collapsedGroups,
            hitsAssigned,
            orphanHits,
        )
}
