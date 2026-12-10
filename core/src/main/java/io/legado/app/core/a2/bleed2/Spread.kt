package io.legado.app.core.a2.bleed2

import kotlin.math.ceil

/**
 * 晕染扩散结果。
 *
 * @param covered 图层内落进扩散圆的像素数
 * @param outOfBoundsPixels 越出图层矩形的候选像素数
 * @param clipped 扩散被图层边界截断（本栅格口径与越界同触发：有候选像素出界）
 * @param outOfBounds 存在越界像素
 * @param invalid 图层尺寸非法或半径 ≤0（含非有限值），未产出覆盖
 */
data class SpreadResult(
    val covered: Int,
    val outOfBoundsPixels: Int,
    val clipped: Boolean,
    val outOfBounds: Boolean,
    val invalid: Boolean,
)

/**
 * 以源点为中心按半径做栅格膨胀。
 *
 * 为什么按像素圆枚举而不是解析求面积：内核要给出可对账的覆盖像素数与越界像素数，
 * 解析式只给面积，无法回答「哪些像素被截在边界外」；栅格口径虽粗一档，但两个计数
 * 都能逐像素回源。
 */
object Spread {

    /**
     * 扩散入口。
     *
     * @param width 图层宽（像素）
     * @param height 图层高（像素）
     * @param cx 源点横坐标
     * @param cy 源点纵坐标
     * @param radius 扩散半径；≤0 或非有限判 invalid
     */
    fun diffuse(width: Int, height: Int, cx: Int, cy: Int, radius: Double): SpreadResult {
        val invalid = width <= 0 || height <= 0 || radius <= 0.0 || !radius.isFinite()
        if (invalid) {
            return SpreadResult(covered = 0, outOfBoundsPixels = 0, clipped = false, outOfBounds = false, invalid = true)
        }

        val r = ceil(radius).toInt()
        var covered = 0
        var outOfBounds = 0
        for (dy in -r..r) {
            for (dx in -r..r) {
                if (dx * dx + dy * dy > r * r) continue
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until width && y in 0 until height) {
                    covered++
                } else {
                    outOfBounds++
                }
            }
        }
        val clipped = outOfBounds > 0
        return SpreadResult(
            covered = covered,
            outOfBoundsPixels = outOfBounds,
            clipped = clipped,
            outOfBounds = outOfBounds > 0,
            invalid = false,
        )
    }
}
