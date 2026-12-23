package io.legado.app.core.host.regexblank

/**
 * 调试空态只读累计统计：事件总数、规则为空次数、样本为空次数、语法错误次数、
 * 非空态放行次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ruleEmpty 规则为空场景装配次数。
 * @property sampleEmpty 样本为空场景装配次数。
 * @property syntaxError 语法错误场景装配次数。
 * @property ready 规则与样本均可正常试跑、未进空态的次数。
 */
data class RegexblankStats(
    val events: Long,
    val ruleEmpty: Long,
    val sampleEmpty: Long,
    val syntaxError: Long,
    val ready: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: RegexblankStats = RegexblankStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ruleEmpty" to ruleEmpty,
        "sampleEmpty" to sampleEmpty,
        "syntaxError" to syntaxError,
        "ready" to ready,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class RegexblankStatsRecorder {

    private var events = 0L
    private var ruleEmpty = 0L
    private var sampleEmpty = 0L
    private var syntaxError = 0L
    private var ready = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次规则为空。 */
    fun recordRuleEmpty() {
        ruleEmpty++
    }

    /** 登记一次样本为空。 */
    fun recordSampleEmpty() {
        sampleEmpty++
    }

    /** 登记一次语法错误。 */
    fun recordSyntaxError() {
        syntaxError++
    }

    /** 登记一次非空态放行。 */
    fun recordReady() {
        ready++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RegexblankStats = RegexblankStats(events, ruleEmpty, sampleEmpty, syntaxError, ready)
}
