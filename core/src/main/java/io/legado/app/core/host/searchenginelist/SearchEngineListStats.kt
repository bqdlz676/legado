package io.legado.app.core.host.searchenginelist

/**
 * 引擎列表状态机只读累计统计：事件总数、被拒数、非法数、稳定排序数、兜底数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（禁用态选中、全禁用选中、越界引用）
 * @param invalid 引用了不存在引擎的事件数
 * @param stabled 排序时出现序号冲突、按 id 字典序稳定裁决的次数
 * @param fallback 展示名为空白、以 id 占位兜底的条数
 */
data class SearchEngineListStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val stabled: Long,
    val fallback: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SearchEngineListStats = SearchEngineListStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "stabled" to stabled.toInt(),
        "fallback" to fallback.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SearchEngineListStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var stabled = 0L
    private var fallback = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法引用（目标引擎不存在）。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次序号冲突稳定裁决。 */
    fun recordStabled() {
        stabled++
    }

    /** 登记一条空白名以 id 占位。 */
    fun recordFallback() {
        fallback++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SearchEngineListStats =
        SearchEngineListStats(events, rejected, invalid, stabled, fallback)
}
