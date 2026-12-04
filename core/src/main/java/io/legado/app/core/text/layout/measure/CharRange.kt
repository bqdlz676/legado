package io.legado.app.core.text.layout.measure

/**
 * 每行字数舒适区间裁决结果。
 *
 * 〔口径〕[lower]/[upper] 为允许字数上下限；[narrow] 标明窄屏下调是否生效；
 * [invalid] 标明区间回落到默认横排带宽（规格脏值或上下限倒置），调用方不得拿它当舒适区裁决。
 */
data class CharRangeBand(
    val lower: Int,
    val upper: Int,
    val narrow: Boolean,
    val invalid: Boolean,
)

/**
 * 每行字数舒适区间：横竖排各给一套上下限，窄屏整体下调，可注入覆写带宽。
 *
 * 为什么横竖排分开：竖单列与横排行的可容字数口径不同，共用横排带宽会把竖排全书误判成过短；
 * 两套带宽由本件出，上层不得跨排复用。
 *
 * 〔注入项〕构造可换横竖排默认带宽、窄屏阈值与下调量；[range] 入参 [override] 可临时覆写
 * （校样 / 试排版用），覆写仍走窄屏下调与倒置回落同一套口径。
 */
class CharRange(
    private val horizontal: IntRange = DEFAULT_HORIZONTAL,
    private val vertical: IntRange = DEFAULT_VERTICAL,
    private val narrowThresholdPx: Double = DEFAULT_NARROW_THRESHOLD_PX,
    private val narrowDrop: Int = DEFAULT_NARROW_DROP,
) {

    /**
     * 按规格取舒适区间。
     *
     * @param spec 度量规格；invalid 时直接回落默认带宽并标 invalid。
     * @param override 临时覆写带宽；null 走构造注入的横竖排默认值。
     */
    fun range(spec: MeasureSpec, override: IntRange? = null): CharRangeBand {
        if (spec.invalid) {
            return fallback(narrow = false)
        }
        val base = override ?: if (spec.vertical) vertical else horizontal
        val narrow = spec.screenShortSidePx < narrowThresholdPx
        val rawLower = if (narrow) base.first - narrowDrop else base.first
        val upper = if (narrow) base.last - narrowDrop else base.last
        // 字数下限不得为负：窄屏下调击穿 1 时回收到 1，再交倒置回落判据。
        val lower = maxOf(1, rawLower)
        if (upper < lower) {
            // 上下限倒置是配置脏值：不裁出负带宽，回落默认横排并留 invalid 痕。
            return fallback(narrow = false)
        }
        return CharRangeBand(lower = lower, upper = upper, narrow = narrow, invalid = false)
    }

    private fun fallback(narrow: Boolean): CharRangeBand =
        CharRangeBand(
            lower = DEFAULT_HORIZONTAL.first,
            upper = DEFAULT_HORIZONTAL.last,
            narrow = narrow,
            invalid = true,
        )

    companion object {
        /** 横排舒适区间：每行 30~45 字。 */
        val DEFAULT_HORIZONTAL: IntRange = 30..45

        /** 竖排舒适区间：单列可容字数少于横排行，下限上限同步下调。 */
        val DEFAULT_VERTICAL: IntRange = 22..36

        /** 窄屏短边阈值（px）：短边小于此值整体下调。 */
        const val DEFAULT_NARROW_THRESHOLD_PX: Double = 320.0

        /** 窄屏上下限各下调的字数。 */
        const val DEFAULT_NARROW_DROP: Int = 5
    }
}
