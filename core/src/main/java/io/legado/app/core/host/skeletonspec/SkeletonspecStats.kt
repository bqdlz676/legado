package io.legado.app.core.host.skeletonspec

/**
 * 骨架规格只读累计统计：事件总数、被拒数、三类型装配次数、窄屏裁剪次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（未知类型码、非法宽度、空闲态裁剪等）
 * @param byDetail 详情页规格装配次数
 * @param byShelf 书架页规格装配次数
 * @param bySearch 搜索页规格装配次数
 * @param narrowed 发生窄屏裁剪（裁掉至少一块）的次数
 */
data class SkeletonspecStats(
    val events: Long,
    val rejected: Long,
    val byDetail: Long,
    val byShelf: Long,
    val bySearch: Long,
    val narrowed: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: SkeletonspecStats = SkeletonspecStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "byDetail" to byDetail.toInt(),
        "byShelf" to byShelf.toInt(),
        "bySearch" to bySearch.toInt(),
        "narrowed" to narrowed.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SkeletonspecStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var byDetail = 0L
    private var byShelf = 0L
    private var bySearch = 0L
    private var narrowed = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次详情页规格装配。 */
    fun recordDetail() {
        byDetail++
    }

    /** 登记一次书架页规格装配。 */
    fun recordShelf() {
        byShelf++
    }

    /** 登记一次搜索页规格装配。 */
    fun recordSearch() {
        bySearch++
    }

    /** 登记一次窄屏裁剪。 */
    fun recordNarrowed() {
        narrowed++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SkeletonspecStats =
        SkeletonspecStats(events, rejected, byDetail, byShelf, bySearch, narrowed)
}
