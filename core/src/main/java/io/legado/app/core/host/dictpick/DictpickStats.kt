package io.legado.app.core.host.dictpick

/**
 * 取词清洗只读累计统计：解析次数、剥标点次数、异体归并次数、空结果次数、
 * 非法区间次数、最长挑选次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与清洗规则；两个口径分开，
 * 避免「为了统计好看」反过来改词面判定。
 *
 * @property parses 进入清洗的解析次数。
 * @property stripped 首尾标点空白被剥掉的次数。
 * @property variants 异体字被归并为标准字的次数。
 * @property empty 清洗后无有效词的次数。
 * @property invalid 区间被判定非法的次数。
 * @property longest 触发最长有效词挑选的次数。
 */
data class DictpickStats(
    val parses: Long,
    val stripped: Long,
    val variants: Long,
    val empty: Long,
    val invalid: Long,
    val longest: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: DictpickStats = DictpickStats(0L, 0L, 0L, 0L, 0L, 0L)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "parses" to parses,
        "stripped" to stripped,
        "variants" to variants,
        "empty" to empty,
        "invalid" to invalid,
        "longest" to longest,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class DictpickStatsRecorder {

    private var parses = 0L
    private var stripped = 0L
    private var variants = 0L
    private var empty = 0L
    private var invalid = 0L
    private var longest = 0L

    /** 登记一次解析。 */
    fun recordParse() {
        parses++
    }

    /** 登记一次剥标点。 */
    fun recordStripped() {
        stripped++
    }

    /** 登记一次异体归并。 */
    fun recordVariant() {
        variants++
    }

    /** 登记一次空结果。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法区间。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次最长挑选。 */
    fun recordLongest() {
        longest++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): DictpickStats = DictpickStats(
        parses,
        stripped,
        variants,
        empty,
        invalid,
        longest,
    )
}
