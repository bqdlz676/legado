package io.legado.app.core.search.suggest.mix

/**
 * 一次建议生成留痕：各来源贡献数、去重数、是否兜底。
 *
 * 为什么单独留痕：合并层要回答「这一屏建议从哪来、压了几条、是不是兜底态」；计数集中在本件，
 * 排序 / 去重件只回报数字，不自行拼文案。轨迹可逐条记录后取不可变快照 [snapshot]；
 * 本件不读时钟、不联网，计数只在内存累加。
 */
class SuggestTrace private constructor(
    private val contributions: MutableMap<SuggestSource, Int>,
    private var _deduped: Int,
    private var _fallback: Boolean,
) {

    constructor() : this(
        mutableMapOf(
            SuggestSource.HISTORY to 0,
            SuggestSource.PREFIX to 0,
            SuggestSource.HOT to 0,
        ),
        0,
        false,
    )

    /** 记一个来源贡献 count 条；count ≤ 0 不计。 */
    fun record(source: SuggestSource, count: Int) {
        if (count <= 0) return
        contributions[source] = (contributions[source] ?: 0) + count
    }

    /** 累计去重压制条数；count ≤ 0 不计。 */
    fun markDeduped(count: Int) {
        if (count > 0) _deduped += count
    }

    /** 标记本次生成走了无命中兜底。 */
    fun markFallback() {
        _fallback = true
    }

    /** 取某来源贡献数；未记过返回 0。 */
    fun contributionOf(source: SuggestSource): Int = contributions[source] ?: 0

    /** 取不可变快照：贡献表复制出列，外部改不动内部计数。 */
    fun snapshot(): SuggestTraceSnapshot =
        SuggestTraceSnapshot(contributions.toMap(), _deduped, _fallback)

    companion object {
        /** 空轨迹：三来源 0 贡献、0 去重、非兜底。 */
        fun empty(): SuggestTrace = SuggestTrace()
    }
}

/**
 * [SuggestTrace] 的不可留痕快照：供渲染 / 观测层只读消费。
 *
 * @param contributions 各来源贡献条数；键封闭于 [SuggestSource]
 * @param deduped 本次被同文本压制的条数
 * @param fallback 是否走了无命中兜底
 */
data class SuggestTraceSnapshot(
    val contributions: Map<SuggestSource, Int>,
    val deduped: Int,
    val fallback: Boolean,
)
