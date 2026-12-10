package io.legado.app.core.host.reliefblank

/**
 * 空态判定只读累计统计：检查次数、三类空态次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与空态分类与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property inspected 检查次数。
 * @property lineZero 线宽为 0 次数。
 * @property depthInvalid 压深非法次数。
 * @property dotZero 点径为 0 次数。
 * @property invalid 负值非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class ReliefblankStats(
    val inspected: Long,
    val lineZero: Long,
    val depthInvalid: Long,
    val dotZero: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: ReliefblankStats = ReliefblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Any?> = mapOf(
        "inspected" to inspected.toInt(),
        "lineZero" to lineZero.toInt(),
        "depthInvalid" to depthInvalid.toInt(),
        "dotZero" to dotZero.toInt(),
        "invalid" to invalid.toInt(),
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReliefblankStatsRecorder {

    private var inspected = 0L
    private var lineZero = 0L
    private var depthInvalid = 0L
    private var dotZero = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordInspect(nowMs: Long) {
        inspected++
        lastStamp = nowMs
    }

    /** 登记一次线宽为 0。 */
    fun recordLineZero() {
        lineZero++
    }

    /** 登记一次压深非法。 */
    fun recordDepthInvalid() {
        depthInvalid++
    }

    /** 登记一次点径为 0。 */
    fun recordDotZero() {
        dotZero++
    }

    /** 登记一次负值非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReliefblankStats = ReliefblankStats(
        inspected,
        lineZero,
        depthInvalid,
        dotZero,
        invalid,
        lastStamp,
    )
}
