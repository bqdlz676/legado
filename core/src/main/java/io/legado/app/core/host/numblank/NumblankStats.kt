package io.legado.app.core.host.numblank

/**
 * 空态判定只读累计统计：检查次数、三类空态次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与空态分类与文案选择；两个口径分开，
 * 避免「为了统计好看」反过来改判定口径。
 *
 * @property inspected 检查次数。
 * @property blankNumber 编号为空次数。
 * @property blankDigits 位数为 0 次数。
 * @property blankSize 字号非法次数。
 * @property invalid 字数负数非法被拒收的次数。
 * @property lastStamp 最近一次检查注入的时间戳；从未检查时为 0。
 */
data class NumblankStats(
    val inspected: Long,
    val blankNumber: Long,
    val blankDigits: Long,
    val blankSize: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: NumblankStats = NumblankStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。计数为 Int，时间戳保留 Long。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "inspected" to inspected.toInt(),
        "blankNumber" to blankNumber.toInt(),
        "blankDigits" to blankDigits.toInt(),
        "blankSize" to blankSize.toInt(),
        "invalid" to invalid.toInt(),
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class NumblankStatsRecorder {

    private var inspected = 0L
    private var blankNumber = 0L
    private var blankDigits = 0L
    private var blankSize = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次检查。 */
    fun recordInspect(nowMs: Long) {
        inspected++
        lastStamp = nowMs
    }

    /** 登记一次编号为空。 */
    fun recordNumberEmpty() {
        blankNumber++
    }

    /** 登记一次位数为 0。 */
    fun recordDigitZero() {
        blankDigits++
    }

    /** 登记一次字号非法。 */
    fun recordSizeInvalid() {
        blankSize++
    }

    /** 登记一次字数负数非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumblankStats = NumblankStats(
        inspected,
        blankNumber,
        blankDigits,
        blankSize,
        invalid,
        lastStamp,
    )
}
