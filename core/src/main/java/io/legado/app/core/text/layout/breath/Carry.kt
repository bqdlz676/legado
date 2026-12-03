package io.legado.app.core.text.layout.breath

/**
 * 跨行残余承接结果（不可变）。
 *
 * @property perLinePx 每行摊得的残余 px；starvation 时返下限缝，invalid 时返基准缝。
 * @property starvation 均摊后低于下限缝，已托底到下限，不许把字挤成零距。
 * @property overdrawn 残余为负，已归 0 后照常均摊的留痕。
 * @property invalid 剩余行数 ≤0，无法均摊，回落基准缝。
 */
data class CarryResult(
    val perLinePx: Double,
    val starvation: Boolean,
    val overdrawn: Boolean,
    val invalid: Boolean,
)

/**
 * 跨行残余承接：页内未排完的残余缝宽按剩余行数均摊到各行。
 *
 * 〔均摊口径〕每行份额 = 残余 / 剩余行数；份额低于下限缝标 starvation 并托底到下限，
 * 零距会把相邻字黏成一团，下限比外观更硬。残余为负标 overdrawn，先归 0 再均摊。
 * 剩余行数 ≤0 判 invalid，回落基准缝，不做除零。
 */
class Carry(
    private val minGapPx: Double = DEFAULT_MIN_GAP,
) {

    /**
     * 出每行摊得的残余缝。
     *
     * @param residuePx 待均摊残余 px。
     * @param lineCount 剩余行数；≤0 判 invalid。
     * @param baseGapPx 基准缝 px；invalid 时回落此值。
     */
    fun carry(residuePx: Double, lineCount: Int, baseGapPx: Double): CarryResult {
        if (lineCount <= 0) {
            return CarryResult(baseGapPx, starvation = false, overdrawn = false, invalid = true)
        }
        val overdrawn = residuePx < 0
        val settled = if (overdrawn) 0.0 else residuePx
        val share = settled / lineCount
        val starvation = share < minGapPx
        val perLine = if (starvation) minGapPx else share
        return CarryResult(perLine, starvation, overdrawn, invalid = false)
    }

    companion object {

        /** 默认下限缝 px：再低字就黏连。 */
        const val DEFAULT_MIN_GAP: Double = 1.0
    }
}
