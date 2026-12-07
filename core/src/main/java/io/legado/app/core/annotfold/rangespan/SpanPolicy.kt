package io.legado.app.core.annotfold.rangespan

/**
 * 折叠区间归并口径策略（不可变纯数据）。
 *
 * 为什么独立成件：相接是否并、内层是否剔除属可配置规则，集中此处定义，避免分支里散落
 * 魔法数；同一策略对象贯穿归一、合并、剔内层全流程，口径一致可复核。
 *
 * @param joinAdjacent 相接段（end == next.start）是否并入同一段；false 时仅真重叠
 * （next.start < end）才并
 * @param dropContained 包含关系是否只保外层：内层段（被另一段完整包住）剔除留痕；
 * false 时包含段不剔，按普通重叠 / 相接口径处理
 */
data class SpanPolicy(
    val joinAdjacent: Boolean,
    val dropContained: Boolean,
) {
    companion object {
        /** 缺省：相接并入、包含剔内层；两条口径都贴近折叠归并的展示预期。 */
        const val DEFAULT_JOIN_ADJACENT: Boolean = true
        const val DEFAULT_DROP_CONTAINED: Boolean = true

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultPolicy(): SpanPolicy =
            SpanPolicy(
                joinAdjacent = DEFAULT_JOIN_ADJACENT,
                dropContained = DEFAULT_DROP_CONTAINED,
            )
    }
}
