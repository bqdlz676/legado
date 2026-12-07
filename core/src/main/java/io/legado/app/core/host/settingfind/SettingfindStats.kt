package io.legado.app.core.host.settingfind

/**
 * 搜索状态机只读累计统计：事件总数、被拒数、四档命中数、截断丢弃数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改打分规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（如截断上限非正）
 * @param titlePrefix 标题前缀命中条数
 * @param titleContain 标题包含命中条数
 * @param keywordHit 补充关键词命中条数
 * @param initialHit 拼音首字母命中条数
 * @param droppedTail 超出截断上限被丢弃的命中条数
 */
data class SettingfindStats(
    val events: Long,
    val rejected: Long,
    val titlePrefix: Long,
    val titleContain: Long,
    val keywordHit: Long,
    val initialHit: Long,
    val droppedTail: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: SettingfindStats = SettingfindStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "titlePrefix" to titlePrefix.toInt(),
        "titleContain" to titleContain.toInt(),
        "keywordHit" to keywordHit.toInt(),
        "initialHit" to initialHit.toInt(),
        "droppedTail" to droppedTail.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SettingfindStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var titlePrefix = 0L
    private var titleContain = 0L
    private var keywordHit = 0L
    private var initialHit = 0L
    private var droppedTail = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一条标题前缀命中。 */
    fun recordTitlePrefix() {
        titlePrefix++
    }

    /** 登记一条标题包含命中。 */
    fun recordTitleContain() {
        titleContain++
    }

    /** 登记一条补充关键词命中。 */
    fun recordKeywordHit() {
        keywordHit++
    }

    /** 登记一条首字母命中。 */
    fun recordInitialHit() {
        initialHit++
    }

    /** 登记一条被截断丢弃的命中。 */
    fun recordDropped() {
        droppedTail++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SettingfindStats =
        SettingfindStats(events, rejected, titlePrefix, titleContain, keywordHit, initialHit, droppedTail)
}
