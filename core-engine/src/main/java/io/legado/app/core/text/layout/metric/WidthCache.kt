package io.legado.app.core.text.layout.metric

import java.util.LinkedHashMap

/**
 * 按「码点 + 字号档」缓存字宽比值（宽/字号），超上限按 LRU 淘汰。
 *
 * 为什么字号分档而不按精确字号缓存：同一本书字号只有少数几档，按精确值存会把缓存
 * 打成碎片；档内字形比例近似常数，存比值 w/fontSize，命中时按当前字号线性还原，
 * 档内线性缩放误差可忽略，命中率反而高。
 */
class WidthCache(
    private val bandHeight: Float = DEFAULT_BAND_HEIGHT,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {

    private data class Key(val codePoint: Int, val sizeBand: Int)

    // accessOrder = true：LinkedHashMap 按访问序排列，队首即最久未用，淘汰时摘队首。
    private val entries = LinkedHashMap<Key, Float>(16, 0.75f, true)

    /** 命中次数（含同档命中）。 */
    var hits: Int = 0
        private set

    /** 未命中次数：真正走到测量/查表的次数。 */
    var misses: Int = 0
        private set

    /** LRU 淘汰条数。 */
    var evictions: Int = 0
        private set

    private fun bandOf(fontSize: Float): Int =
        if (fontSize <= 0f) 0 else (fontSize / bandHeight).toInt()

    /**
     * 命中：取缓存比值乘当前字号；未命中：调 [resolver] 算绝对宽，折算成比值回流。
     * [resolver] 入参为码点与字号，返回绝对宽。
     */
    fun widthOf(codePoint: Int, fontSize: Float, resolver: (codePoint: Int, fontSize: Float) -> Float): Float {
        val key = Key(codePoint, bandOf(fontSize))
        val ratio = entries[key]
        if (ratio != null) {
            hits++
            return ratio * fontSize
        }
        misses++
        val width = resolver(codePoint, fontSize)
        entries[key] = if (fontSize > 0f) width / fontSize else 0f
        if (entries.size > maxEntries) evictOldest()
        return width
    }

    /** 摘最久未用一条；accessOrder 下迭代顺序就是访问序。 */
    private fun evictOldest() {
        val iterator = entries.entries.iterator()
        if (iterator.hasNext()) {
            iterator.next()
            iterator.remove()
            evictions++
        }
    }

    /** 命中率：无样本时为 0。 */
    fun hitRate(): Double =
        if (hits + misses == 0) 0.0 else hits.toDouble() / (hits + misses)

    fun size(): Int = entries.size

    fun clear() {
        entries.clear()
        hits = 0
        misses = 0
        evictions = 0
    }

    companion object {
        const val DEFAULT_BAND_HEIGHT: Float = 2f
        const val DEFAULT_MAX_ENTRIES: Int = 2048
    }
}
