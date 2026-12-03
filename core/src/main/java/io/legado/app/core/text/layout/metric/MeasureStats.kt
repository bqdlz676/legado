package io.legado.app.core.text.layout.metric

/**
 * 测量统计：调用次数、缓存命中数、兜底次数、平均字宽。
 *
 * 为什么统计与测量分开：缓存命中不产生真实测量，兜底测量不算实测；两类都要能
 * 单独计数，上层才能判断「是不是一直在靠保守兜底排字」，而不是只看总宽对不对。
 */
class MeasureStats {

    /** [MeasurePolicy.width] 调用次数（按行/段计，不按字计）。 */
    var measureCalls: Int = 0
        private set

    /** 缓存命中次数。 */
    var cacheHits: Int = 0
        private set

    /** 走兜底测量器的字数。 */
    var fallbackCount: Int = 0
        private set

    /** 参与宽累加的字数（代理对计 1，组合标记不计入基字宽累加之外的额外字位）。 */
    var charCount: Int = 0
        private set

    private var totalWidthAccum: Float = 0f

    /** 记录本字宽：字数与累加宽同步入账。 */
    fun recordChar(width: Float) {
        charCount++
        totalWidthAccum += width
    }

    fun recordCacheHit() {
        cacheHits++
    }

    fun noteFallback(count: Int) {
        fallbackCount += count
    }

    fun recordCall() {
        measureCalls++
    }

    /** 平均字宽；无样本时为 0。 */
    fun averageCharWidth(): Float =
        if (charCount == 0) 0f else totalWidthAccum / charCount

    fun totalWidth(): Float = totalWidthAccum

    fun reset() {
        measureCalls = 0
        cacheHits = 0
        fallbackCount = 0
        charCount = 0
        totalWidthAccum = 0f
    }
}
