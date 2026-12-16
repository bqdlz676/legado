package io.legado.app.core.text.layout.blend

import kotlin.math.roundToInt

/**
 * 模式混合后的 alpha 合成：先按 [BlendMode] 混出混合色，再按 alpha 在底色与混合色间加权。
 *
 * 〔口径〕alpha 越 [0,1] 先钳制并标 [Result.clamped]；alpha=0 结果等同底层标
 * [Result.transparent]；alpha=1 结果只由上层与模式决定标 [Result.opaque]。
 * 混合端走整数乘除，纯白底叠上层不允许出现浮点尾差漂移。
 */
object AlphaComposite {

    /** 合成结果：输出 RGB + 三态标记；alpha 回传钳后有效值。 */
    data class Result(
        val rgb: List<Int>,
        val alpha: Double,
        val clamped: Boolean,
        val transparent: Boolean,
        val opaque: Boolean,
    )

    /**
     * @param base 底层 RGB（三通道）；输出通道再钳一次 0..255。
     * @param top  上层 RGB（三通道）。
     * @param mode 通道混合模式。
     * @param alpha 上层不透明度，期望域 [0,1]；越界钳制并标记。
     */
    fun composite(base: List<Int>, top: List<Int>, mode: BlendMode, alpha: Double): Result {
        // NaN 不参与域判定（coerceIn 对 NaN 不收敛），按脏输入归零并留 clamped 痕。
        val nan = alpha.isNaN()
        val clamped = nan || alpha < 0.0 || alpha > 1.0
        val a = if (nan) 0.0 else alpha.coerceIn(0.0, 1.0)
        if (a == 0.0) {
            // 完全透明：逐位回底层，不做任何加权。
            val rgb = base.map { it.coerceIn(0, 255) }
            return Result(rgb, 0.0, clamped, transparent = true, opaque = false)
        }
        if (a == 1.0) {
            // 完全不透明：混合色即最终色，不再回掺底层。
            val rgb = base.indices.map { i -> mode.blend(base[i], top.getOrElse(i) { base[i] }) }
            return Result(rgb, 1.0, clamped, transparent = false, opaque = true)
        }
        val rgb = base.indices.map { i ->
            // 上层通道缺列时回落底层，避免错配长度直接抛越界。
            val blended = mode.blend(base[i], top.getOrElse(i) { base[i] })
            val mixed = base[i] + a * (blended - base[i])
            mixed.roundToInt().coerceIn(0, 255)
        }
        return Result(rgb, a, clamped, transparent = false, opaque = false)
    }
}
