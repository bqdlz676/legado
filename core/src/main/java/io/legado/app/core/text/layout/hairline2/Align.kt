package io.legado.app.core.text.layout.hairline2

import kotlin.math.abs
import kotlin.math.floor

/**
 * 亚像素对齐结果：线中心吸附到像素格或半格后的偏移与标记。
 *
 * @property original 吸附前的连续坐标（px）。
 * @property snapped 吸附后的格点坐标；invalid 时回到 original。
 * @property offset 施加的偏移量（snapped − original）；invalid 回落 0。
 * @property adjusted 吸附确实挪动了中心：覆盖分布被改变，视觉粗细随之变化，故标 adjusted。
 * @property invalid 锚点偏移超 [INVALID_OFFSET_PX] 或坐标非有限：不挪动，offset 归 0。
 */
data class AlignResult(
    val original: Float,
    val snapped: Float,
    val offset: Float,
    val adjusted: Boolean,
    val invalid: Boolean,
)

object Align {

    /** 允许吸附挪动的最大偏移：半像素。超过说明上层锚点与线中心矛盾，硬挪会扯断线形。 */
    const val INVALID_OFFSET_PX: Float = 0.5F

    /** 线宽低于 1px 时按半格吸附；达到 1px 及以上才按整格吸附。 */
    private const val WHOLE_LINE_PX: Float = 1.0F

    /**
     * 把线中心就近吸附到格点：细线吸附半格，粗线吸附整格。
     */
    fun align(centerPx: Float, lineWidthPx: Float): AlignResult {
        if (!centerPx.isFinite()) return invalid(centerPx)
        val pitch = if (lineWidthPx < WHOLE_LINE_PX) 0.5F else 1.0F
        val snapped = snapToGrid(centerPx, pitch)
        return resolve(centerPx, snapped)
    }

    /**
     * 上层已给出落格锚点时的对齐：校验锚点与中心的偏移是否在半像素内，超界回落不挪。
     */
    fun alignAnchor(centerPx: Float, anchorPx: Float): AlignResult {
        if (!centerPx.isFinite() || !anchorPx.isFinite()) return invalid(centerPx)
        return resolve(centerPx, anchorPx)
    }

    private fun resolve(centerPx: Float, snappedPx: Float): AlignResult {
        val offset = snappedPx - centerPx
        if (abs(offset) > INVALID_OFFSET_PX) return invalid(centerPx)
        val adjusted = offset != 0F
        return AlignResult(centerPx, snappedPx, offset, adjusted, invalid = false)
    }

    private fun snapToGrid(centerPx: Float, pitch: Float): Float =
        floor(centerPx / pitch + 0.5F) * pitch

    private fun invalid(centerPx: Float): AlignResult =
        AlignResult(centerPx, centerPx, 0F, adjusted = false, invalid = true)
}
