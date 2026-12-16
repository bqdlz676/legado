package io.legado.app.core.text.layout.ruling

/**
 * 界行位置编排：按规格算出每条竖界线在栏宽上的像素位置，严格递增、不重不漏。
 *
 * 〔出线条〕outerFrameOnly 只出首末两条外框；否则外框两条必出，中间每 everyN 列补一条。
 * 〔去重口径〕外框与 everyN 倍数在 0 / 末列重合时只留一条，重合条数记 dedup；
 * 〔边界口径〕位置恒落在 [0, colCount*colPitchPx] 内，出界或乱序属内部不变量，check 拦下。
 */
class Rules {

    /** 一次编排结果。 */
    data class RulingRule(
        val positions: List<Double>,
        val invalid: Boolean,
        val dedupCount: Int,
    ) {
        /** 是否发生过重合去重。 */
        val dedup: Boolean get() = dedupCount > 0
    }

    /** 按规格编排界线位置；结构脏规格返空列表，不抛。 */
    fun rules(spec: GridSpec): RulingRule {
        if (spec.colCount <= 0 || spec.colPitchPx <= 0) {
            return RulingRule(positions = emptyList(), invalid = true, dedupCount = 0)
        }
        val pitch = spec.colPitchPx
        val upper = spec.colCount * pitch
        val raw = mutableListOf<Double>()
        raw.add(0.0)
        raw.add(upper)
        if (!spec.outerFrameOnly) {
            val step = spec.effectiveEveryN.coerceAtLeast(1)
            var k = step
            while (k <= spec.colCount) {
                raw.add(k * pitch)
                k += step
            }
        }
        raw.sort()
        val distinct = mutableListOf<Double>()
        var dedup = 0
        for (pos in raw) {
            if (distinct.isNotEmpty() && distinct.last() == pos) {
                dedup += 1
                continue
            }
            distinct.add(pos)
        }
        // 内部不变量：严格递增且落在上界内；违例属实现错，不留给下游脏数据。
        check(distinct.size <= 1 || distinct.zipWithNext().all { (a, b) -> b > a })
        check(distinct.all { it >= 0.0 && it <= upper + EPS })
        return RulingRule(positions = distinct, invalid = false, dedupCount = dedup)
    }

    companion object {
        /** 浮点比较余量：末列位置与上界尾差不判出界。 */
        private const val EPS: Double = 1e-9
    }
}
