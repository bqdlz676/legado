package io.legado.app.core.a2.frost2

/**
 * 玻璃底色着色结果。
 *
 * @param composite 合成后不透明度 0..1；clear 时为 0
 * @param alpha 钳制后的底色 alpha
 * @param strength 着色强度（原样保留，合成时按 0..1 取入）
 * @param clamped 输入 alpha 越界被钳到 0..1
 * @param clear 合成不透明度为 0，直接透传底层，不着色
 */
data class TintResult(
    val composite: Double,
    val alpha: Double,
    val strength: Double,
    val clamped: Boolean,
    val clear: Boolean,
)

/**
 * 玻璃底色与不透明度合成。
 *
 * 为什么 clear 单独成支路：不透明度为 0 时着色计算没有意义，直接透传
 * 底层，避免上层再画一层全透明色块白付遍历成本。
 */
object Tint {

    /**
     * 合成底色 alpha 与着色强度。
     *
     * @param baseAlpha 底色不透明度；越界钳 0..1 并标 clamped
     * @param strength 着色强度；合成时取入 0..1
     */
    fun apply(baseAlpha: Double, strength: Double): TintResult {
        val clamped = baseAlpha < 0.0 || baseAlpha > 1.0
        val alpha = baseAlpha.coerceIn(0.0, 1.0)
        val s = strength.coerceIn(0.0, 1.0)
        val composite = (alpha * s).coerceIn(0.0, 1.0)
        // 合成不透明度为 0 即透传底层：底色透明或强度为 0 都走这条支路
        val clear = composite == 0.0
        return TintResult(
            composite = composite,
            alpha = alpha,
            strength = strength,
            clamped = clamped,
            clear = clear,
        )
    }
}
