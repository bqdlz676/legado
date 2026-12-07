package io.legado.app.core.host.dictcard

/**
 * 卡片估算只读累计统计：估算次数、需展开次数、词条超长降级次数、空释义次数、
 * 非法输入次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与行高规则；两个口径分开，
 * 避免「为了统计好看」反过来改高度估算。
 *
 * @property measures 进入估算的次数。
 * @property expanded 判定需要展开的次数。
 * @property degraded 词条超长降级的次数。
 * @property empty 释义为零的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class DictcardStats(
    val measures: Long,
    val expanded: Long,
    val degraded: Long,
    val empty: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: DictcardStats = DictcardStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "measures" to measures,
        "expanded" to expanded,
        "degraded" to degraded,
        "empty" to empty,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DictcardStatsRecorder {

    private var measures = 0L
    private var expanded = 0L
    private var degraded = 0L
    private var empty = 0L
    private var invalid = 0L

    /** 登记一次估算。 */
    fun recordMeasure() {
        measures++
    }

    /** 登记一次需展开。 */
    fun recordExpanded() {
        expanded++
    }

    /** 登记一次超长降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空释义。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DictcardStats = DictcardStats(
        measures,
        expanded,
        degraded,
        empty,
        invalid,
    )
}
