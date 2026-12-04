package io.legado.app.core.text.layout.blend

/**
 * 混合图层：RGB + 不透明度 + 模式；构造即做边界规整，脏输入留标记不静默吞。
 *
 * 〔口径〕rgb 任一通道越界钳 0..255 标 [clamped]；alpha 越 [0,1] 一并钳制并计入
 * [clamped]；alpha ≤ 0 标 [empty]，在图层链中整层跳过，不参与合成。
 */
data class Layer(
    val rgb: List<Int>,
    val alpha: Double,
    val mode: BlendMode,
    val clamped: Boolean = false,
    val empty: Boolean = false,
    val modeInvalid: Boolean = false,
) {

    companion object {

        /** 构造工厂：钳 rgb 通道与 alpha 域；alpha ≤ 0 判空层。 */
        fun of(
            rgb: List<Int>,
            alpha: Double,
            mode: BlendMode,
            modeInvalid: Boolean = false,
        ): Layer {
            var rgbClamped = false
            val fixedRgb = rgb.map { v ->
                if (v < 0 || v > 255) {
                    rgbClamped = true
                    v.coerceIn(0, 255)
                } else {
                    v
                }
            }
            // NaN 同属脏 alpha：coerceIn 不收敛 NaN，显式归零并计入 clamped 痕。
            val nan = alpha.isNaN()
            val alphaClamped = nan || alpha < 0.0 || alpha > 1.0
            val a = if (nan) 0.0 else alpha.coerceIn(0.0, 1.0)
            return Layer(
                rgb = fixedRgb,
                alpha = a,
                mode = mode,
                clamped = rgbClamped || alphaClamped,
                empty = a <= 0.0,
                modeInvalid = modeInvalid,
            )
        }

        /** 名称解码构造：模式名未命中回落 NORMAL，invalid 标记透传给统计。 */
        fun parse(rgb: List<Int>, alpha: Double, modeName: String?): Layer {
            val decoded = BlendMode.decode(modeName)
            return of(rgb, alpha, decoded.mode, decoded.invalid)
        }
    }
}
