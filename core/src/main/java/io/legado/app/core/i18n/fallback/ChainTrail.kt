package io.legado.app.core.i18n.fallback

/**
 * 回退链路留痕件：把逐级取值结果展开成逐条记录，供上层展示「命中在哪一级 / 试过哪些语言」。
 *
 * 为什么独立成件：取值回执只带命中级，留痕展开独立成件便于测试与审计；
 * 纯 JVM 纯函数，记录不可变。非法请求在未命中时追加一条 INVALID_REQUEST 记录，
 * 不并入正常链级（级别记 -1）。
 */
object ChainTrail {

    /** 单条记录状态：HIT 命中；MISS 该级未中；INVALID_REQUEST 请求标签本身非法。 */
    enum class Status { HIT, MISS, INVALID_REQUEST }

    /** 单条留痕：[tag] 语言标签；[level] 链内级别（-1 表示非法请求附加记录）；[status] 状态。 */
    data class Record(
        val tag: String,
        val level: Int,
        val status: Status,
    )

    /** 留痕汇总：[records] 按探测序；[hit] 是否最终命中，与取值结论一致。 */
    data class Trail(
        val records: List<Record>,
        val hit: Boolean,
    )

    /**
     * 由取值结果展开留痕：命中态链上各级记 MISS，命中级记 HIT；
     * 未命中态全链 MISS，链标 invalid 时再补一条非法请求记录。
     */
    fun fromLookup(
        chain: LocaleFallbackChain.FallbackChain,
        result: ChainLookup.LookupResult,
    ): Trail {
        val records = ArrayList<Record>()
        when (result) {
            is ChainLookup.LookupResult.Resolved -> {
                chain.ordered.forEachIndexed { index, tag ->
                    val status = if (index == result.hit.level) Status.HIT else Status.MISS
                    records.add(Record(tag = tag, level = index, status = status))
                }
            }
            is ChainLookup.LookupResult.Miss -> {
                chain.ordered.forEachIndexed { index, tag ->
                    records.add(Record(tag = tag, level = index, status = Status.MISS))
                }
                if (chain.invalid) {
                    records.add(Record(tag = chain.requested, level = -1, status = Status.INVALID_REQUEST))
                }
            }
        }
        return Trail(records = records, hit = result is ChainLookup.LookupResult.Resolved)
    }
}
