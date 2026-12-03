package io.legado.app.core.text.layout.ladder

import kotlin.math.coerceAtLeast

/**
 * 标题整块不可拆判定回执：装饰块 + 标题 + 最少正文行必须同页，不放任标题孤悬页末。
 *
 * @property kept 落在本页。
 * @property moved 整块挪下一页。
 * @property oversize 标题自身高过整版心，独占一页（不再强绑正文行）。
 */
data class KeepDecision(
    val kept: Boolean,
    val moved: Boolean,
    val oversize: Boolean,
)

/**
 * 整块不可拆判定入口：只算标题块能不能留在本页剩余空间，不做断行、不画装饰。
 */
object KeepTogether {

    /** 标题后至少要连带的正文行数：不足这几行，标题宁可整块挪走，不留孤悬标题。 */
    private const val DEFAULT_MIN_BODY_LINES = 2

    /**
     * 判标题能否落在本页剩余空间。
     *
     * 〔口径〕所需高 = 装饰块高 + 标题高 + 最少正文行 × 行高；可用高 = 剩余行数 × 行高。
     * 标题自身高过整版心时归 [KeepDecision.oversize] 独占一页，不参与余量比较。
     *
     * @param headingHeightPx 标题自身 em 盒高（px）。
     * @param linesAvailable 本页剩余正文行数。
     * @param decorHeightPx 装饰块高（线框与上间距折算，px）。
     * @param lineHeightPx 正文单行行高（px）。
     * @param pageHeightPx 整版心高（px），oversize 判据。
     * @param minBodyLines 最少连带正文行数，默认 [DEFAULT_MIN_BODY_LINES]。
     */
    fun keep(
        headingHeightPx: Float,
        linesAvailable: Int,
        decorHeightPx: Float,
        lineHeightPx: Float,
        pageHeightPx: Float,
        minBodyLines: Int = DEFAULT_MIN_BODY_LINES,
    ): KeepDecision {
        if (headingHeightPx > pageHeightPx) {
            return KeepDecision(kept = true, moved = false, oversize = true)
        }
        val bodyLines = minBodyLines.coerceAtLeast(0)
        val needed = decorHeightPx + headingHeightPx + bodyLines * lineHeightPx
        val available = linesAvailable.coerceAtLeast(0) * lineHeightPx
        return if (needed <= available) {
            KeepDecision(kept = true, moved = false, oversize = false)
        } else {
            KeepDecision(kept = false, moved = true, oversize = false)
        }
    }
}
