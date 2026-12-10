package io.legado.app.core.a2.starmag2

import kotlin.math.cbrt

/**
 * 星点半径求解：由相对亮度与画布缩放出纸面半径（纯 JVM 内核）。
 *
 * 为什么半径收口在本件：亮度到半径是纯几何映射，渲染层拿半径回执自贴；
 * 本件不持画布尺寸、不绑平台绘制类型。
 */
object Size {

    /** 缩放低于此值视为不可见：再算半径也落不到一个可见像素上，直接记 0。 */
    private const val MIN_SCALE = 1e-3

    /**
     * 半径回执（不可变纯数据）。
     *
     * @param radius 星点半径；invisible / invalid 时为 0
     * @param invisible 画布缩放过小，星点不可见
     * @param capped 半径超出上限被钳回
     * @param invalid 亮度 / 缩放 / 基准半径 / 半径上限任一非有限或不满足几何条件
     */
    data class Result(
        val radius: Double,
        val invisible: Boolean,
        val capped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 由亮度与缩放求半径：radius = baseRadius × 亮度^(1/3) × scale。
     *
     * 口径：
     * 1. 亮度非有限 / ≤0，或缩放、基准半径、半径上限非有限 / ≤0 → invalid，半径记 0；
     * 2. 缩放 < 1e-3 标 invisible，半径记 0（不占绘制名额，也不进上限比较）；
     * 3. 半径超上限钳到上限并标 capped；亮度开立方避免亮星半径暴涨成光斑。
     */
    fun radius(
        brightness: Double,
        scale: Double,
        baseRadius: Double,
        maxRadius: Double,
    ): Result {
        if (!brightness.isFinite() || brightness <= 0.0 ||
            !scale.isFinite() ||
            !baseRadius.isFinite() || baseRadius <= 0.0 ||
            !maxRadius.isFinite() || maxRadius <= 0.0
        ) {
            return Result(0.0, invisible = false, capped = false, invalid = true)
        }

        if (scale < MIN_SCALE) {
            return Result(0.0, invisible = true, capped = false, invalid = false)
        }

        var r = baseRadius * cbrt(brightness) * scale
        var capped = false
        if (r > maxRadius) {
            r = maxRadius
            capped = true
        }
        if (r < 0.0) r = 0.0
        return Result(r, invisible = false, capped = capped, invalid = false)
    }
}
