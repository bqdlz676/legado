package io.legado.app.core.host.transblankz

/**
 * 翻译空态只读累计统计：判定次数、就绪次数、降级次数、原文空态次数、译文空态次数、
 * 引擎全失败次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与空态归类；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @property inspects 发起的空态判定次数（复位不计）。
 * @property ready 无空态的次数。
 * @property degraded 部分引擎失败但仍出译文的次数。
 * @property sourceBlank 原文为空的判定次数。
 * @property targetBlank 译文为空的判定次数。
 * @property engineFailed 引擎全部失败的判定次数。
 * @property invalid 输入被判定非法的次数。
 */
data class TransblankzStats(
    val inspects: Long,
    val ready: Long,
    val degraded: Long,
    val sourceBlank: Long,
    val targetBlank: Long,
    val engineFailed: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: TransblankzStats = TransblankzStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "inspects" to inspects,
        "ready" to ready,
        "degraded" to degraded,
        "sourceBlank" to sourceBlank,
        "targetBlank" to targetBlank,
        "engineFailed" to engineFailed,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TransblankzStatsRecorder {

    private var inspects = 0L
    private var ready = 0L
    private var degraded = 0L
    private var sourceBlank = 0L
    private var targetBlank = 0L
    private var engineFailed = 0L
    private var invalid = 0L

    /** 登记一次空态判定请求。 */
    fun recordInspect() {
        inspects++
    }

    /** 登记一次就绪现场。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次部分失败的降级现场。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次原文空态。 */
    fun recordSourceBlank() {
        sourceBlank++
    }

    /** 登记一次译文空态。 */
    fun recordTargetBlank() {
        targetBlank++
    }

    /** 登记一次引擎全失败空态。 */
    fun recordEngineFailed() {
        engineFailed++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TransblankzStats = TransblankzStats(
        inspects,
        ready,
        degraded,
        sourceBlank,
        targetBlank,
        engineFailed,
        invalid,
    )
}
