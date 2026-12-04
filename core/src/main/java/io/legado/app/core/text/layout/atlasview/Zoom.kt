package io.legado.app.core.text.layout.atlasview

/**
 * 焦点缩放回执：新视口与三类标记。
 *
 * @property view 缩放后的视口；[invalid] 时原样回传入参视口。
 * @property invalid 缩放因子 ≤0 或非有限，本次缩放未生效。
 * @property clamped 缩放级别被钳进 [minScale, maxScale]。
 * @property focusClamped 焦点越出视口被钳回视口内。
 */
data class ZoomResult(
    val view: ViewBox,
    val invalid: Boolean,
    val clamped: Boolean,
    val focusClamped: Boolean,
)

/**
 * 焦点缩放：以视口内某点为锚放大 / 缩小，保证锚点下的图坐标缩放前后折算回屏幕同一处。
 *
 * 〔不变量〕设缩放前 scale、pan，屏幕焦点 (fx, fy)，对应图点
 * q = ((fx − panX)/scale, (fy − panY)/scale)；新级别 s' 下平移必须满足
 * panX' = fx − qx·s'、panY' = fy − qy·s'，同一图点落在同一屏幕坐标。焦点先钳回视口
 * 内再做折算；缩放级别钳进 [minScale, maxScale]，钳中即标 [ZoomResult.clamped]。
 * 本件不夹图版边界，平移回收口归 [Bound]。
 */
object Zoom {

    /**
     * @param view 缩放前视口。
     * @param factor 缩放乘子（>0 且有限；非法时本次不生效）。
     * @param focusX 焦点屏幕 x（px，越界钳回）。
     * @param focusY 焦点屏幕 y（px，越界钳回）。
     * @param viewW 视口宽（px）。
     * @param viewH 视口高（px）。
     * @param minScale 缩放级别下界，默认 0.5。
     * @param maxScale 缩放级别上界，默认 8。
     */
    fun zoom(
        view: ViewBox,
        factor: Double,
        focusX: Double,
        focusY: Double,
        viewW: Double,
        viewH: Double,
        minScale: Double = 0.5,
        maxScale: Double = 8.0,
    ): ZoomResult {
        val factorBad = !factor.isFinite() || factor <= 0.0
        if (factorBad) {
            return ZoomResult(view = view, invalid = true, clamped = false, focusClamped = false)
        }

        val safeViewW = if (!viewW.isFinite() || viewW <= 0.0) 0.0 else viewW
        val safeViewH = if (!viewH.isFinite() || viewH <= 0.0) 0.0 else viewH

        val focusXRaw = if (!focusX.isFinite()) 0.0 else focusX
        val focusYRaw = if (!focusY.isFinite()) 0.0 else focusY
        val safeFocusX = focusXRaw.coerceIn(0.0, safeViewW)
        val safeFocusY = focusYRaw.coerceIn(0.0, safeViewH)
        val focusClamped = safeFocusX != focusXRaw || safeFocusY != focusYRaw

        val low = minOf(minScale, maxScale)
        val high = maxOf(minScale, maxScale)
        val rawScale = view.scale * factor
        val clamped = rawScale < low || rawScale > high
        val newScale = rawScale.coerceIn(low, high)

        val imageX = (safeFocusX - view.panX) / view.scale
        val imageY = (safeFocusY - view.panY) / view.scale
        val newPanX = safeFocusX - imageX * newScale
        val newPanY = safeFocusY - imageY * newScale

        val settled = view.copy(
            panX = newPanX,
            panY = newPanY,
            scale = newScale,
            clamped = view.clamped || clamped,
        )
        return ZoomResult(
            view = settled,
            invalid = false,
            clamped = clamped,
            focusClamped = focusClamped,
        )
    }
}
