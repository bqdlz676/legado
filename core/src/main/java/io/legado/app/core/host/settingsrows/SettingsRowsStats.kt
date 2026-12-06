package io.legado.app.core.host.settingsrows

/**
 * 设置行卡统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐派单 §5 统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = HEADER / 禁用行被点击驳回；
 * 非法数 = 引用了不存在的行 / 分组；去重数 = 重复 id 合并掉的条数；
 * 隐藏组数 = 只有 HEADER 或零行而被自动隐藏的分组数。
 * 本包无钳制 / 换位 / 截断支路，对应字段不设。
 */
data class SettingsRowsStats(
    val events: Int = 0,
    val rejected: Int = 0,
    val invalid: Int = 0,
    val deduped: Int = 0,
    val hiddenGroups: Int = 0,
) {

    companion object {

        /** 空基线：五项计数全部归零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SettingsRowsStats = SettingsRowsStats()
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events,
        "rejected" to rejected,
        "invalid" to invalid,
        "deduped" to deduped,
        "hiddenGroups" to hiddenGroups,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SettingsRowsStatsRecorder {

    private var events = 0
    private var rejected = 0
    private var invalid = 0
    private var deduped = 0
    private var hiddenGroups = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截（HEADER / 禁用行）。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法引用（行 / 分组不存在）。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一条重复 id 被合并。 */
    fun recordDeduped() {
        deduped++
    }

    /** 登记一个空分组被自动隐藏。 */
    fun recordHiddenGroup() {
        hiddenGroups++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SettingsRowsStats =
        SettingsRowsStats(events, rejected, invalid, deduped, hiddenGroups)
}
