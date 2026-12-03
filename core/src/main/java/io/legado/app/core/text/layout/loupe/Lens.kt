package io.legado.app.core.text.layout.loupe

import kotlin.math.max
import kotlin.math.min

/**
 * 镜片规格裁决痕。
 *
 * 〔为什么单列三值〕坏参数必须在本件内回落而不是抛异常：上层按住手指才拉起镜片，
 * 规格一旦落空就要有一张默认镜片兜底，不能让选词手势直接掉回空态。
 */
enum class LensSpecStatus {

    /** 镜片宽 / 高 / 放大倍数任一非正或非有限：回落默认规格。 */
    INVALID,

    /** 放大倍数越钳制区间、或手指间隙为负：已钳回合法区间，输入本身可用。 */
    CLAMPED,

    /** 输入全部落在合法区间。 */
    OK,
}

/**
 * 放大镜镜片规格：纯几何参数，不可变，不触碰 View / Paint / 资产。
 *
 * 〔口径〕
 *  - [lensW] / [lensH] 是镜框在屏幕上的物理尺寸（px）；[zoom] 是放大区内容相对屏幕的倍率。
 *  - [fingerGapPx] 是镜框底边与手指落点之间的竖向间隙：间隙为负等于把镜框压到手指上，
 *    会遮住用户正按着的字，故钳 0 并留 [LensSpecStatus.CLAMPED] 痕。
 *  - [pageW] / [pageH] 是页面可用尺寸（px），只作定位与翻转基准，本件不校验其正负。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一实例两次取字段必得同一结果。
 */
data class Lens(
    val lensW: Float,
    val lensH: Float,
    val zoom: Float,
    val fingerGapPx: Float,
    val pageW: Float,
    val pageH: Float,
    val status: LensSpecStatus,
) {

    companion object {

        /** 非法回落：默认镜框宽（px）。 */
        const val DEFAULT_LENS_W: Float = 120f

        /** 非法回落：默认镜框高（px）。 */
        const val DEFAULT_LENS_H: Float = 100f

        /** 非法回落：默认放大倍率。 */
        const val DEFAULT_ZOOM: Float = 1.8f

        /** 默认倍率下限（可注入覆盖）。 */
        const val DEFAULT_ZOOM_MIN: Float = 1.2f

        /** 默认倍率上限（可注入覆盖）。 */
        const val DEFAULT_ZOOM_MAX: Float = 3.0f

        /**
         * 由原始规格拼镜片；坏参数回落默认，越界参数钳回区间并留痕。
         *
         * @param lensW 镜框宽（px）；≤0 或非有限判 [LensSpecStatus.INVALID]。
         * @param lensH 镜框高（px）；≤0 或非有限判 [LensSpecStatus.INVALID]。
         * @param zoom 放大倍率；≤0 或非有限判 [LensSpecStatus.INVALID]，越区间钳制。
         * @param fingerGapPx 镜框与手指的竖向间隙（px）；<0 钳 0 标 [LensSpecStatus.CLAMPED]。
         * @param pageW 页面可用宽（px）。
         * @param pageH 页面可用高（px）。
         * @param zoomMin 可注入倍率下限；与上限倒置时按小者为下限。
         * @param zoomMax 可注入倍率上限。
         */
        fun of(
            lensW: Float,
            lensH: Float,
            zoom: Float,
            fingerGapPx: Float,
            pageW: Float,
            pageH: Float,
            zoomMin: Float = DEFAULT_ZOOM_MIN,
            zoomMax: Float = DEFAULT_ZOOM_MAX,
        ): Lens {
            val sizeInvalid = !lensW.isFinite() || !lensH.isFinite() ||
                lensW <= 0f || lensH <= 0f
            val zoomInvalid = !zoom.isFinite() || zoom <= 0f
            if (sizeInvalid || zoomInvalid) {
                return Lens(
                    lensW = DEFAULT_LENS_W,
                    lensH = DEFAULT_LENS_H,
                    zoom = DEFAULT_ZOOM,
                    fingerGapPx = 0f,
                    pageW = pageW,
                    pageH = pageH,
                    status = LensSpecStatus.INVALID,
                )
            }

            val lo = min(zoomMin, zoomMax)
            val hi = max(zoomMin, zoomMax)
            val zoomOutOfRange = zoom < lo || zoom > hi
            val gapBad = !fingerGapPx.isFinite() || fingerGapPx < 0f
            val clamped = zoomOutOfRange || gapBad

            return Lens(
                lensW = lensW,
                lensH = lensH,
                zoom = zoom.coerceIn(lo, hi),
                fingerGapPx = if (gapBad) 0f else fingerGapPx,
                pageW = pageW,
                pageH = pageH,
                status = if (clamped) LensSpecStatus.CLAMPED else LensSpecStatus.OK,
            )
        }
    }
}
