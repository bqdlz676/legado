package io.legado.app.core.text.layout.luma

/**
 * 拉伸上下端点：由低 / 高分位亮度各取一端，再夹进墨底与纸感保护区间。
 *
 * 〔保护口径〕端点必须落在 [floorLum, ceilLum] 内：低于 floorLum 抬到 floorLum、高于
 * ceilLum 压到 ceilLum，越界夹制标 clamped。floorLum 是最深墨不许再压死黑的下限，
 * ceilLum 是最浅纸底不许拉成纯白的上限。
 * 〔无效口径〕floorLum ≥ ceilLum（保护区间自身非法）判 invalid；端点跨度过小（小于
 * [minSpan]）判 invalid，回落默认端点：区间合法时回落保护边界 floor/ceil，区间本身
 * 非法时回落内置常量 [FALLBACK_LOW]/[FALLBACK_HIGH]。
 * 〔稀疏传导〕分位插值判出的 sparse 随端点结果上抛，上层据此对极端页降级处理。
 */
data class StretchEnds(
    val low: Int,
    val high: Int,
    val span: Int,
    val empty: Boolean,
    val invalid: Boolean,
    val clamped: Boolean,
    val sparse: Boolean,
) {

    companion object {
        /** 端点最小亮度跨度；小于此值线性拉伸会把窄区间放大成满幅对比。 */
        const val DEFAULT_MIN_SPAN: Int = 8

        /** 保护区间自身非法时的内置回落端点：留墨底 16、留纸感 239。 */
        const val FALLBACK_LOW: Int = 16
        const val FALLBACK_HIGH: Int = 239

        /**
         * 算拉伸端点。[lowPct]/[highPct] 为 0..1 分位；[floorLum]/[ceilLum] 为保护边界；
         * [minSpan] 为最小跨度闸。
         */
        fun ends(
            hist: Histogram,
            lowPct: Double,
            highPct: Double,
            floorLum: Int,
            ceilLum: Int,
            minSpan: Int = DEFAULT_MIN_SPAN,
        ): StretchEnds {
            if (floorLum >= ceilLum) {
                return StretchEnds(
                    low = FALLBACK_LOW,
                    high = FALLBACK_HIGH,
                    span = FALLBACK_HIGH - FALLBACK_LOW,
                    empty = false,
                    invalid = true,
                    clamped = false,
                    sparse = false,
                )
            }
            if (hist.total == 0) {
                return StretchEnds(
                    low = floorLum,
                    high = ceilLum,
                    span = ceilLum - floorLum,
                    empty = true,
                    invalid = true,
                    clamped = false,
                    sparse = false,
                )
            }

            val lo = Percentile.pct(hist, lowPct)
            val hi = Percentile.pct(hist, highPct)
            val sparse = lo.sparse || hi.sparse
            var a = lo.level ?: floorLum
            var b = hi.level ?: ceilLum
            if (a > b) { val t = a; a = b; b = t }

            var clamped = lo.clamped || hi.clamped
            if (a < floorLum) { a = floorLum; clamped = true }
            if (a > ceilLum) { a = ceilLum; clamped = true }
            if (b < floorLum) { b = floorLum; clamped = true }
            if (b > ceilLum) { b = ceilLum; clamped = true }

            if (b - a < minSpan) {
                return StretchEnds(
                    low = floorLum,
                    high = ceilLum,
                    span = ceilLum - floorLum,
                    empty = false,
                    invalid = true,
                    clamped = clamped,
                    sparse = sparse,
                )
            }
            return StretchEnds(a, b, b - a, empty = false, invalid = false, clamped = clamped, sparse = sparse)
        }
    }
}
