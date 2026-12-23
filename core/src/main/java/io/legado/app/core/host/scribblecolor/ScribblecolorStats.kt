package io.legado.app.core.host.scribblecolor

/**
 * 颜色判定只读累计统计：判定次数、就绪次数、退化次数、非法次数、需描边次数、
 * 偏亮笔色次数、偏暗笔色次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与配色规则；两个口径分开，
 * 避免「为了统计好看」反过来改对比阈值。
 *
 * @property inspects 发起的颜色判定次数（复位不计）。
 * @property ready 对比充足的次数。
 * @property degraded 对比不足需描边的次数。
 * @property invalid 输入被判定非法的次数。
 * @property outlineNeeded 需描边的判定次数。
 * @property penLight 笔色偏亮的判定次数。
 * @property penDark 笔色偏暗的判定次数。
 */
data class ScribblecolorStats(
    val inspects: Long,
    val ready: Long,
    val degraded: Long,
    val invalid: Long,
    val outlineNeeded: Long,
    val penLight: Long,
    val penDark: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: ScribblecolorStats = ScribblecolorStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "inspects" to inspects,
        "ready" to ready,
        "degraded" to degraded,
        "invalid" to invalid,
        "outlineNeeded" to outlineNeeded,
        "penLight" to penLight,
        "penDark" to penDark,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ScribblecolorStatsRecorder {

    private var inspects = 0L
    private var ready = 0L
    private var degraded = 0L
    private var invalid = 0L
    private var outlineNeeded = 0L
    private var penLight = 0L
    private var penDark = 0L

    /** 登记一次颜色判定请求。 */
    fun recordInspect() {
        inspects++
    }

    /** 登记一次对比充足现场。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次对比不足现场。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次需描边判定。 */
    fun recordOutlineNeeded() {
        outlineNeeded++
    }

    /** 登记一次笔色偏亮。 */
    fun recordPenLight() {
        penLight++
    }

    /** 登记一次笔色偏暗。 */
    fun recordPenDark() {
        penDark++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ScribblecolorStats = ScribblecolorStats(
        inspects,
        ready,
        degraded,
        invalid,
        outlineNeeded,
        penLight,
        penDark,
    )
}
