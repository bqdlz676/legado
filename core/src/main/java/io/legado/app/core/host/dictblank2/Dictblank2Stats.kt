package io.legado.app.core.host.dictblank2

/**
 * 空态判定只读累计统计：判定次数、未取到词次数、无释义次数、释义全空白次数、
 * 有内容次数、混合降级次数、非法入参次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与归类规则；两个口径分开，
 * 避免「为了统计好看」反过来改空态归类。
 *
 * @property resolves 进入判定的次数。
 * @property noWord 未取到词的次数。
 * @property noSense 无释义的次数。
 * @property senseBlank 释义全为空白的次数。
 * @property ready 有正常内容的次数。
 * @property degraded 含空白释义的混合降级次数。
 * @property invalid 入参被判定非法的次数。
 */
data class Dictblank2Stats(
    val resolves: Long,
    val noWord: Long,
    val noSense: Long,
    val senseBlank: Long,
    val ready: Long,
    val degraded: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: Dictblank2Stats = Dictblank2Stats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "resolves" to resolves,
        "noWord" to noWord,
        "noSense" to noSense,
        "senseBlank" to senseBlank,
        "ready" to ready,
        "degraded" to degraded,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class Dictblank2StatsRecorder {

    private var resolves = 0L
    private var noWord = 0L
    private var noSense = 0L
    private var senseBlank = 0L
    private var ready = 0L
    private var degraded = 0L
    private var invalid = 0L

    /** 登记一次判定。 */
    fun recordResolve() {
        resolves++
    }

    /** 登记一次未取到词。 */
    fun recordNoWord() {
        noWord++
    }

    /** 登记一次无释义。 */
    fun recordNoSense() {
        noSense++
    }

    /** 登记一次释义全空白。 */
    fun recordSenseBlank() {
        senseBlank++
    }

    /** 登记一次有正常内容。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次混合降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次非法入参。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dictblank2Stats = Dictblank2Stats(
        resolves,
        noWord,
        noSense,
        senseBlank,
        ready,
        degraded,
        invalid,
    )
}
