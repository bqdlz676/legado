package io.legado.app.core.text.layout.atlasview

/**
 * 边界裁决回执：收口后的视口与四类标记。
 *
 * @property view 收口后的视口；[invalid] 时原样回传入参视口。
 * @property invalid 图版 / 视口尺寸任一 ≤0 或非有限，无法折算边界。
 * @property centered 某一方向折算后内容不大于视口，平移归 0（图比屏幕小就别乱拖）。
 * @property clamped 某一方向内容大于视口，平移被夹进 [0, 内容 − 视口]。
 * @property tooZoomed 缩放超可注入上界，已压回上界。
 */
data class BoundResult(
    val view: ViewBox,
    val invalid: Boolean,
    val centered: Boolean,
    val clamped: Boolean,
    val tooZoomed: Boolean,
)

/**
 * 图版边界收口：按当前 scale 折算内容尺寸，把平移夹回可见区间。
 *
 * 〔边界口径〕图版比视口小（含等宽等高）时该方向平移归 0 标 [BoundResult.centered]，
 * 避免小图被拖到无内容区；图版比视口大时平移夹在 [0, 内容 − 视口] 标 [BoundResult.clamped]。
 * 尺寸非法直接原样回传标 [BoundResult.invalid]，不猜默认尺寸。缩放超上界先压回上界
 * 标 [BoundResult.tooZoomed]，再用压回后的级别折算平移区间。
 */
object Bound {

    /**
     * @param view 待收口视口。
     * @param plateW 图版原宽（px，未折算缩放）。
     * @param plateH 图版原高（px，未折算缩放）。
     * @param viewW 视口宽（px）。
     * @param viewH 视口高（px）。
     * @param maxScale 可注入缩放的上界，默认 8。
     */
    fun bound(
        view: ViewBox,
        plateW: Double,
        plateH: Double,
        viewW: Double,
        viewH: Double,
        maxScale: Double = 8.0,
    ): BoundResult {
        val dimsBad = !plateW.isFinite() || plateW <= 0.0 ||
            !plateH.isFinite() || plateH <= 0.0 ||
            !viewW.isFinite() || viewW <= 0.0 ||
            !viewH.isFinite() || viewH <= 0.0
        if (dimsBad) {
            return BoundResult(view = view, invalid = true, centered = false, clamped = false, tooZoomed = false)
        }

        val tooZoomed = view.scale > maxScale
        val safeScale = if (tooZoomed) maxScale else view.scale

        val contentW = plateW * safeScale
        val contentH = plateH * safeScale

        val fitWidth = contentW <= viewW
        val fitHeight = contentH <= viewH

        val safePanX: Double
        val clampedX: Boolean
        if (fitWidth) {
            safePanX = 0.0
            clampedX = false
        } else {
            safePanX = view.panX.coerceIn(0.0, contentW - viewW)
            clampedX = true
        }

        val safePanY: Double
        val clampedY: Boolean
        if (fitHeight) {
            safePanY = 0.0
            clampedY = false
        } else {
            safePanY = view.panY.coerceIn(0.0, contentH - viewH)
            clampedY = true
        }

        val settled = view.copy(
            panX = safePanX,
            panY = safePanY,
            scale = safeScale,
            clamped = view.clamped || clampedX || clampedY,
        )
        return BoundResult(
            view = settled,
            invalid = false,
            centered = fitWidth || fitHeight,
            clamped = clampedX || clampedY,
            tooZoomed = tooZoomed,
        )
    }
}
