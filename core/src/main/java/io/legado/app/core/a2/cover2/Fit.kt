package io.legado.app.core.a2.cover2

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 封面裁剪适配（纯 JVM 内核，零平台依赖）。
 * 为什么适配只出几何回执、不碰画布：裁剪框 / 偏移 / 缩放比是纯几何量，渲染层拿回执自贴；
 * 本件不读图片解码、不绑平台位图类型。
 *
 * 〔三模式口径〕
 * - [Mode.FILL] 等比填满：取较大边缩放比，超出目标的两侧居中裁掉；
 * - [Mode.CONTAIN] 完整显示：取较小边缩放比，整图入画，剩余边留信箱留白；
 * - [Mode.STRETCH] 拉伸：横竖独立缩放，铺满目标，不保持比例。
 */
object Fit {

    /** 适配三模式；互斥。 */
    enum class Mode {

        /** 等比填满，居中裁剪溢出部分。 */
        FILL,

        /** 完整显示，信箱留白。 */
        CONTAIN,

        /** 横纵拉伸，不保持比例。 */
        STRETCH,
    }

    /**
     * 裁剪回执（不可变纯数据）。
     * @param srcW 源图宽（px）；[invalid] 时原样带回便于排障。
     * @param srcH 源图高（px）。
     * @param dstW 目标宽（px）。
     * @param dstH 目标高（px）。
     * @param mode 采用的适配模式。
     * @param scaleX 横向缩放比；FILL / CONTAIN 与纵向相等。
     * @param scaleY 纵向缩放比。
     * @param scale 代表性缩放比：等比模式即统一比；拉伸模式取横竖比几何均根，供平均缩放比统计。
     * @param cropX 裁剪框左上 X（源图坐标系）。
     * @param cropY 裁剪框左上 Y。
     * @param cropW 裁剪框宽；FILL 为源图可见窗，其余为整张源图。
     * @param cropH 裁剪框高。
     * @param offsetX 目标坐标系内的留白偏移（CONTAIN 信箱居中用）；其余模式为 0。
     * @param offsetY 目标坐标系内的留白偏移。
     * @param clamped 裁剪框越出源图边界，已被夹回边界内；true 时框内面积不等于几何理想窗。
     * @param invalid 源图或目标尺寸 ≤0；尺寸非正没有可适配的纸面。
     */
    data class CropResult(
        val srcW: Int,
        val srcH: Int,
        val dstW: Int,
        val dstH: Int,
        val mode: Mode,
        val scaleX: Float,
        val scaleY: Float,
        val scale: Float,
        val cropX: Int,
        val cropY: Int,
        val cropW: Int,
        val cropH: Int,
        val offsetX: Int,
        val offsetY: Int,
        val clamped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口适配计算。
     * @param srcW 源图宽；≤0 判 [CropResult.invalid]。
     * @param srcH 源图高；≤0 判 [CropResult.invalid]。
     * @param dstW 目标宽；≤0 判 [CropResult.invalid]。
     * @param dstH 目标高；≤0 判 [CropResult.invalid]。
     * @param mode 适配模式。
     */
    fun fit(srcW: Int, srcH: Int, dstW: Int, dstH: Int, mode: Mode): CropResult {
        if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) {
            return CropResult(
                srcW = srcW, srcH = srcH, dstW = dstW, dstH = dstH,
                mode = mode, scaleX = 0f, scaleY = 0f, scale = 0f,
                cropX = 0, cropY = 0, cropW = 0, cropH = 0,
                offsetX = 0, offsetY = 0, clamped = false, invalid = true,
            )
        }

        when (mode) {
            Mode.FILL -> {
                // 取较大边比：保证两边都铺满，溢出的两侧被裁。
                val scale = max(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
                var cropW = (dstW / scale).roundToInt()
                var cropH = (dstH / scale).roundToInt()
                var cropX = (srcW - cropW) / 2
                var cropY = (srcH - cropH) / 2
                // 取整后理论窗可能擦边越界，夹回源图边界并留 clamped 痕；不裁出源图外。
                val over = cropX < 0 || cropY < 0 || cropX + cropW > srcW || cropY + cropH > srcH
                if (over) {
                    cropX = max(0, cropX)
                    cropY = max(0, cropY)
                    cropW = min(cropW, srcW - cropX)
                    cropH = min(cropH, srcH - cropY)
                }
                return CropResult(
                    srcW, srcH, dstW, dstH, mode, scale, scale, scale,
                    cropX, cropY, cropW, cropH, offsetX = 0, offsetY = 0,
                    clamped = over, invalid = false,
                )
            }

            Mode.CONTAIN -> {
                // 取较小边比：整图入画，剩余边由 offset 居中留信箱。
                val scale = min(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
                val drawnW = (srcW * scale).roundToInt()
                val drawnH = (srcH * scale).roundToInt()
                val offsetX = (dstW - drawnW) / 2
                val offsetY = (dstH - drawnH) / 2
                return CropResult(
                    srcW, srcH, dstW, dstH, mode, scale, scale, scale,
                    cropX = 0, cropY = 0, cropW = srcW, cropH = srcH,
                    offsetX = offsetX, offsetY = offsetY,
                    clamped = false, invalid = false,
                )
            }

            Mode.STRETCH -> {
                // 横纵独立比，不保持比例；代表比取几何均根，避免单向拉伸把均值算偏。
                val scaleX = dstW.toFloat() / srcW
                val scaleY = dstH.toFloat() / srcH
                val scale = sqrt(scaleX * scaleY)
                return CropResult(
                    srcW, srcH, dstW, dstH, mode, scaleX, scaleY, scale,
                    cropX = 0, cropY = 0, cropW = srcW, cropH = srcH,
                    offsetX = 0, offsetY = 0,
                    clamped = false, invalid = false,
                )
            }
        }
    }
}
