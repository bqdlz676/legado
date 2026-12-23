package io.legado.app.core.annotate.ranges.merge

/**
 * 区间合并口径策略（不可变纯数据）。
 *
 * 为什么独立成件：相邻是否并、越界是否钳制属可配置规则，集中此处定义，避免分支里散落
 * 魔法数；同一策略对象贯穿归一、钳制、合并全流程，口径一致可复核。
 *
 * @param joinAdjacent 相接段（end == next.start）是否并入同一段；false 时仅真重叠
 * （next.start < end）才并
 * @param clampToChapter 越界段是否钳到章长内；false 时越界段原样留痕剔除，不替用户猜落点
 * @param chapterLengths 各章长度（字，0 起始章序 → 长度）；章长缺失的章不做越界钳制
 */
data class MergePolicy(
    val joinAdjacent: Boolean,
    val clampToChapter: Boolean,
    val chapterLengths: Map<Int, Int>,
) {
    companion object {
        /** 缺省：相接并入、越界钳制；章长表由调用方按正文灌入。 */
        const val DEFAULT_JOIN_ADJACENT: Boolean = true
        const val DEFAULT_CLAMP_TO_CHAPTER: Boolean = true

        /** 缺省策略工厂：章长表可缺省为空，缺章长时跳过越界裁尾。 */
        fun defaultPolicy(chapterLengths: Map<Int, Int> = emptyMap()): MergePolicy =
            MergePolicy(
                joinAdjacent = DEFAULT_JOIN_ADJACENT,
                clampToChapter = DEFAULT_CLAMP_TO_CHAPTER,
                chapterLengths = chapterLengths,
            )
    }

    /** 取指定章长；章长未知返回 null，调用方据此跳过越界钳制。 */
    fun lengthOf(chapterIndex: Int): Int? = chapterLengths[chapterIndex]
}
