package io.legado.app.core.text.layout.silk

import kotlin.math.roundToInt

/**
 * 暖金渐变着色结果：混色后的打包 ARGB，与是否发生过钳制。
 *
 * 〔钳制口径〕[clamped] 为真说明归一化坐标或强度被收进边界；上层可据此回查
 * 视口外推的坐标是否漏传，而非把钳制值当成设计内渐变。
 */
data class GlowResult(
    val argb: Int,
    val clamped: Boolean,
)

/**
 * 按归一化坐标做双线性暖金色差渐变：底色 [baseArgb] 向暖金 [glowArgb] 过渡。
 *
 * 〔双线性口径〕单位正方形四角给定场强：左上 0、右上 / 左下 0.5、右下 1，
 * 先沿 u 插顶边与底边，再沿 v 插出本点场强；场强乘强度 [strength] 后逐通道线性混色。
 * 〔钳制口径〕nx / ny 越界钳到 0..1；strength ≤ 0 或 > 1 钳到 [0,1]；任一发生即标 clamped。
 * 〔非有限口径〕NaN 按 0 收口并标 clamped，避免插值出 NaN 通道污染整屏底色。
 */
object WarmGlow {

    /** 四角场强：左下、左上、右上、右下按行优先便于双线性取边。 */
    private const val W00 = 0.0
    private const val W10 = 0.5
    private const val W01 = 0.5
    private const val W11 = 1.0

    /** 计算 (nx, ny) 处的混色；坐标与强度越界自动钳制并在结果里标注。 */
    fun shade(
        nx: Double,
        ny: Double,
        baseArgb: Int,
        glowArgb: Int,
        strength: Double,
    ): GlowResult {
        var clamped = false

        var u = nx
        if (u.isNaN()) {
            u = 0.0
            clamped = true
        } else if (u < 0.0 || u > 1.0) {
            u = u.coerceIn(0.0, 1.0)
            clamped = true
        }

        var v = ny
        if (v.isNaN()) {
            v = 0.0
            clamped = true
        } else if (v < 0.0 || v > 1.0) {
            v = v.coerceIn(0.0, 1.0)
            clamped = true
        }

        var s = strength
        if (s.isNaN() || s <= 0.0) {
            s = 0.0
            clamped = true
        } else if (s > 1.0) {
            s = 1.0
            clamped = true
        }

        val top = lerp(W00, W10, u)
        val bottom = lerp(W01, W11, u)
        val field = lerp(top, bottom, v)
        val t = field * s

        return GlowResult(argb = blend(baseArgb, glowArgb, t), clamped = clamped)
    }

    private fun lerp(a: Double, b: Double, k: Double): Double = a + (b - a) * k

    /** 逐通道线性混色，四通道各自四舍五入回 0..255。 */
    private fun blend(base: Int, glow: Int, t: Double): Int {
        val a = mixChannel(base, glow, 24, t)
        val r = mixChannel(base, glow, 16, t)
        val g = mixChannel(base, glow, 8, t)
        val b = mixChannel(base, glow, 0, t)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun mixChannel(base: Int, glow: Int, shift: Int, t: Double): Int {
        val bc = channel(base, shift)
        val gc = channel(glow, shift)
        val out = bc + (gc - bc) * t
        return out.roundToInt().coerceIn(0, 255)
    }

    private fun channel(value: Int, shift: Int): Int =
        if (shift == 0) value and 0xFF else (value ushr shift) and 0xFF
}
