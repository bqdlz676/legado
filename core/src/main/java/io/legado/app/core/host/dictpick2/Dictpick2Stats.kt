package io.legado.app.core.host.dictpick2

/**
 * 长按取词只读累计统计：定位次数、超上限截断次数、空结果次数、非法区间次数、
 * 成词次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与取词规则；两个口径分开，
 * 避免「为了统计好看」反过来改词面判定。
 *
 * @property locates 进入定位的次数。
 * @property capped 连续汉字超上限被截断的次数。
 * @property empty 落点非汉字、取不出词的次数。
 * @property invalid 偏移被判定非法的次数。
 * @property words 判定为成词的次数。
 */
data class Dictpick2Stats(
    val locates: Long,
    val capped: Long,
    val empty: Long,
    val invalid: Long,
    val words: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: Dictpick2Stats = Dictpick2Stats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "locates" to locates,
        "capped" to capped,
        "empty" to empty,
        "invalid" to invalid,
        "words" to words,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class Dictpick2StatsRecorder {

    private var locates = 0L
    private var capped = 0L
    private var empty = 0L
    private var invalid = 0L
    private var words = 0L

    /** 登记一次定位。 */
    fun recordLocate() {
        locates++
    }

    /** 登记一次超上限截断。 */
    fun recordCapped() {
        capped++
    }

    /** 登记一次空结果。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法区间。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次成词。 */
    fun recordWord() {
        words++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dictpick2Stats = Dictpick2Stats(
        locates,
        capped,
        empty,
        invalid,
        words,
    )
}
