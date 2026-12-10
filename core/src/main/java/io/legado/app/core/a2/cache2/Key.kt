package io.legado.app.core.a2.cache2

/**
 * 缓存键：来源 + 章节 + 起始偏移三元组。
 * 为什么允许缺字段：离线镜像先到章节、偏移后补的场景常见；缺项不阻断入缓存，
 * 只标 [partialKey]，命中时缺项支路不参与比对，宁可宽命中也不把半截键丢弃。
 *
 * @param source 书源 / 目录来源标识；null 或空白记缺
 * @param chapter 章节标识；null 或空白记缺
 * @param startOffset 章节内起始偏移；null 或负数记缺（偏移不可能为负）
 */
data class CacheKey(
    val source: String?,
    val chapter: String?,
    val startOffset: Int?,
) {

    val sourcePresent: Boolean get() = !source.isNullOrBlank()
    val chapterPresent: Boolean get() = !chapter.isNullOrBlank()
    val offsetPresent: Boolean get() = startOffset != null && startOffset >= 0

    /** 是否缺任一已知字段；三项全齐为 false，任一缺为 true。 */
    val partialKey: Boolean get() = !(sourcePresent && chapterPresent && offsetPresent)

    /**
     * 两键能否互命中：双方都有的字段必须相等；只有一侧有的支路不要求对齐。
     * 为什么不用 data class 自动 equals：null 支路会被硬判不等，半截键永远撞不上全键，
     * 与「缺字段仍可命中」的口径相反。
     */
    fun matches(other: CacheKey): Boolean {
        if (sourcePresent && other.sourcePresent && source != other.source) return false
        if (chapterPresent && other.chapterPresent && chapter != other.chapter) return false
        if (offsetPresent && other.offsetPresent && startOffset != other.startOffset) return false
        return true
    }
}
