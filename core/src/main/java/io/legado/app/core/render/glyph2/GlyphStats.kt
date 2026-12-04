package io.legado.app.core.render.glyph2

/**
 * 字形 / 字距链路画像只读快照：度量次数、缺字段回退数、字距命中 / 未命中。
 *
 * 口径：计数在度量与缓存链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；[snapshot] 冻结一帧，对账基于同一帧数字。
 *
 * @param measures 有效度量次数
 * @param fallbacks 度量中走了比例兜底的次数
 * @param kernHits 字距缓存命中次数
 * @param kernMisses 字距缓存未命中次数
 */
data class GlyphStats2(
    val measures: Long,
    val fallbacks: Long,
    val kernHits: Long,
    val kernMisses: Long,
) {

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: GlyphStats2 = GlyphStats2(0, 0, 0, 0)
    }

    /** 回退占比：无度量记 0，不除零。 */
    val fallbackRatio: Double
        get() = if (measures == 0L) 0.0 else fallbacks.toDouble() / measures

    /** 字距命中率：无请求记 0，不除零。 */
    val kernHitRate: Double
        get() {
            val requests = kernHits + kernMisses
            return if (requests == 0L) 0.0 else kernHits.toDouble() / requests
        }
}

/**
 * 可变累加器：度量事件与字距事件就地上报，[snapshot] 冻结一帧。
 * 本层只计数与求比率，度量归 [Metric2]、缓存归 [Kern2]。
 */
class GlyphStats2Recorder {

    private var measures = 0L
    private var fallbacks = 0L
    private var kernHits = 0L
    private var kernMisses = 0L

    /** 上报一次度量；fellBack=true 表示有字段走了比例兜底。 */
    fun recordMeasure(fellBack: Boolean) {
        measures++
        if (fellBack) fallbacks++
    }

    /** 上报一次字距查询；hit=true 为缓存命中。 */
    fun recordKern(hit: Boolean) {
        if (hit) kernHits++ else kernMisses++
    }

    /** 冻结当前计数为只读快照。 */
    fun snapshot(): GlyphStats2 = GlyphStats2(measures, fallbacks, kernHits, kernMisses)
}
