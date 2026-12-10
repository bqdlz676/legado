package io.legado.app.core.a2.wuxing2

/**
 * 五行查询画像只读快照。
 *
 * @param queryCalls 查询总次数（配色、关系、轮转合计上报）
 * @param unknown 未知五行支路次数
 * @param wrapped 轮转满轮回绕次数
 * @param invalid 方向非法（未知入参）次数
 * @param hits 各五行命中次数；UNKNOWN 单列，无查询为空
 */
data class WuxingStats(
    val queryCalls: Long,
    val unknown: Long,
    val wrapped: Long,
    val invalid: Long,
    val hits: Map<Element, Long>,
) {

    companion object {
        /** 空基线：计数归零、命中表为空，避免下游拆 null。 */
        val Empty: WuxingStats = WuxingStats(0, 0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：配色 / 关系 / 轮转结果就地上报，[snapshot] 冻结一帧。
 * 本层只计数，五行邻接归 [Element]、轮转归 [Cycle]。
 */
class WuxingStatsRecorder {

    private var queryCalls = 0L
    private var unknown = 0L
    private var wrapped = 0L
    private var invalid = 0L
    private val hits = LinkedHashMap<Element, Long>()

    /** 上报一次查询：按支路标记累计，并把命中五行入分布。 */
    fun recordQuery(unknown: Boolean, wrapped: Boolean, invalid: Boolean) {
        queryCalls++
        if (unknown) this.unknown++
        if (wrapped) this.wrapped++
        if (invalid) this.invalid++
    }

    /** 单独记一次五行命中；未知五行也入表，便于对账兜底支路占比。 */
    fun recordHit(element: Element) {
        hits[element] = (hits[element] ?: 0L) + 1L
    }

    /** 取当前画像快照；命中表复制为只读。 */
    fun snapshot(): WuxingStats = WuxingStats(
        queryCalls = queryCalls,
        unknown = unknown,
        wrapped = wrapped,
        invalid = invalid,
        hits = hits.toMap(),
    )
}
