package io.legado.app.core.host.scribbleblank

/**
 * 画布空态只读累计统计：判定次数、就绪次数、退化次数、无笔画次数、触点为空次数、
 * 画布为零次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与空态归类；两个口径分开，
 * 避免「为了统计好看」反过来改归类规则。
 *
 * @property inspects 发起的空态判定次数（复位不计）。
 * @property ready 现场非空且自洽的次数。
 * @property degraded 计数不自洽的次数。
 * @property noStroke 无笔画的判定次数。
 * @property emptyPoints 有笔画但触点为空的次数。
 * @property zeroCanvas 画布尺寸为零的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class ScribbleblankStats(
    val inspects: Long,
    val ready: Long,
    val degraded: Long,
    val noStroke: Long,
    val emptyPoints: Long,
    val zeroCanvas: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ScribbleblankStats = ScribbleblankStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "inspects" to inspects,
        "ready" to ready,
        "degraded" to degraded,
        "noStroke" to noStroke,
        "emptyPoints" to emptyPoints,
        "zeroCanvas" to zeroCanvas,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ScribbleblankStatsRecorder {

    private var inspects = 0L
    private var ready = 0L
    private var degraded = 0L
    private var noStroke = 0L
    private var emptyPoints = 0L
    private var zeroCanvas = 0L
    private var invalid = 0L

    /** 登记一次空态判定请求。 */
    fun recordInspect() {
        inspects++
    }

    /** 登记一次就绪现场。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次计数不自洽现场。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次无笔画空态。 */
    fun recordNoStroke() {
        noStroke++
    }

    /** 登记一次触点为空空态。 */
    fun recordEmptyPoints() {
        emptyPoints++
    }

    /** 登记一次画布为零空态。 */
    fun recordZeroCanvas() {
        zeroCanvas++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ScribbleblankStats = ScribbleblankStats(
        inspects,
        ready,
        degraded,
        noStroke,
        emptyPoints,
        zeroCanvas,
        invalid,
    )
}
