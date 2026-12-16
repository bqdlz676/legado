package io.legado.app.core.text.layout.zone

/**
 * 跨页承接回执：首区如何承接上一页底部残余高度。
 *
 * 〔三态口径〕
 *  - [fresh]：残余 ≤0，本页首区新起排，不承接。
 *  - [clamped]：残余大于首区高，承接内容归满高，溢出留待后续区 / 下页，不把残余劈进下一栏。
 *  - [carried]：让出残余后放不下一个最小行高，整区下移到后续区起排，不劈字行。
 *
 * @property regions 承接后的区域列表；首区几何按残余让出顶部，carried 区原样保留供对账。
 * @property fresh 无残余，新起排。
 * @property clamped 残余超首区高，已归满高。
 * @property carried 承接后不足一行，整区下移。
 * @property continued 本页是否承接了上页残余（fresh 为 false 即承接页，计入被承接页数）。
 */
data class SpanResult(
    val regions: List<Region>,
    val fresh: Boolean,
    val clamped: Boolean,
    val carried: Boolean,
    val continued: Boolean,
)

/**
 * 跨页延续裁决：只调首区几何与留痕标记，不拆字行、不重排其余区。
 */
object Span {

    /** 最小行高默认值（px）：让出残余后可用高低于此值即整区下移。 */
    const val DEFAULT_MIN_LINE_PX: Int = 24

    /**
     * 把上一页底部残余高度 [prevRemainderPx] 交到本页首区。
     *
     * @param regions 本页分区列表；空列表返空回执，不抛。
     * @param prevRemainderPx 上一页底部残余高度（px）；负值按 0 处理。
     * @param minLinePx 最小行高（px）；≤0 回落 [DEFAULT_MIN_LINE_PX]。
     */
    fun span(
        regions: List<Region>,
        prevRemainderPx: Int,
        minLinePx: Int = DEFAULT_MIN_LINE_PX,
    ): SpanResult {
        if (regions.isEmpty()) {
            return SpanResult(emptyList(), fresh = true, clamped = false, carried = false, continued = false)
        }
        val first = regions.first()
        val remainder = prevRemainderPx.coerceAtLeast(0)
        val minLine = minLinePx.coerceAtLeast(1)

        if (remainder <= 0) {
            return SpanResult(regions, fresh = true, clamped = false, carried = false, continued = false)
        }

        if (remainder >= first.heightPx) {
            // 残余超首区高：承接内容归满高，首区几何不动，溢出交给后续区。
            return SpanResult(regions, fresh = false, clamped = true, carried = false, continued = true)
        }

        val usable = first.heightPx - remainder
        if (usable < minLine) {
            // 让出残余后放不下一个最小行：整区下移，首区原样保留，不劈字行。
            return SpanResult(regions, fresh = false, clamped = false, carried = true, continued = true)
        }

        // 首区顶部让出残余高度承接上页尾段，新内容自残余之下起排；其余区不动。
        val carriedFirst = first.copy(topY = first.topY + remainder, bottomY = first.bottomY)
        val adjusted = listOf(carriedFirst) + regions.drop(1)
        return SpanResult(adjusted, fresh = false, clamped = false, carried = false, continued = true)
    }
}
