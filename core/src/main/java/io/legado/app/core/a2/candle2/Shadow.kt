package io.legado.app.core.a2.candle2

import kotlin.math.hypot

/**
 * 烛光投影快照。
 *
 * @param offsetX 投影水平偏移
 * @param offsetY 投影竖直偏移
 * @param length 投影长度；光源贴住遮挡物时取最小距折算
 * @param tipX 投影尖点 x（超出画布已裁剪）
 * @param tipY 投影尖点 y（超出画布已裁剪）
 * @param offscreen 投影尖点超出画布，已裁剪
 * @param invalid 光源距遮挡物为 0，方向不可定，取最小距兜底
 */
data class ShadowResult(
    val offsetX: Double,
    val offsetY: Double,
    val length: Double,
    val tipX: Double,
    val tipY: Double,
    val offscreen: Boolean,
    val invalid: Boolean,
)

/** 烛光投影器：按光源与遮挡体方位求投影偏移，出画布裁剪。 */
object Shadow {

    /** 光源与遮挡物重合时的最小距离（单位），避免除零退化成方向爆炸。 */
    const val MIN_DISTANCE: Double = 1.0

    /** 投影长度折算系数：距离越近影子越长，按反比缩放。 */
    private const val PROJECTION_SCALE: Double = 2.0

    /**
     * 求一处遮挡体的投影。
     *
     * 光源距遮挡物为 0 判 invalid，取最小距 1 兜底，偏移记 0；投影尖点超出画布
     * 标 offscreen 并裁剪到画布边界内。
     */
    fun cast(
        lightX: Double,
        lightY: Double,
        occluderX: Double,
        occluderY: Double,
        canvasW: Double,
        canvasH: Double,
    ): ShadowResult {
        val dx = occluderX - lightX
        val dy = occluderY - lightY
        val dist = hypot(dx, dy)
        val invalid = dist == 0.0
        val safeDist = if (invalid) MIN_DISTANCE else dist
        val dirX = dx / safeDist
        val dirY = dy / safeDist
        // 光源贴住遮挡物（距离 0）判 invalid：长度取最小距兜底，偏移记 0，不按 0 除折算。
        val length = if (invalid) MIN_DISTANCE else PROJECTION_SCALE / safeDist
        val offsetX = if (invalid) 0.0 else dirX * length
        val offsetY = if (invalid) 0.0 else dirY * length
        val boundW = canvasW.coerceAtLeast(0.0)
        val boundH = canvasH.coerceAtLeast(0.0)
        val rawTipX = occluderX + offsetX
        val rawTipY = occluderY + offsetY
        val offscreen = rawTipX < 0.0 || rawTipX > boundW || rawTipY < 0.0 || rawTipY > boundH
        return ShadowResult(
            offsetX = offsetX,
            offsetY = offsetY,
            length = length,
            tipX = rawTipX.coerceIn(0.0, boundW),
            tipY = rawTipY.coerceIn(0.0, boundH),
            offscreen = offscreen,
            invalid = invalid,
        )
    }
}
