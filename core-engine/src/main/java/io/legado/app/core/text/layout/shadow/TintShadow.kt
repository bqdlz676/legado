package io.legado.app.core.text.layout.shadow

import kotlin.math.roundToInt

/**
 * 投影色偏结果（不可变纯数据）：把纯黑投影向纸面墨色插值，避免纯黑影在暖纸底上显脏。
 * 本件只做通道级线性插值与钳制，不持有平台 Color；混色前后的包装 ARGB 由调用方保管。
 *
 * 〔混色口径〕逐通道 `out = base + (tint − base) × mixRatio`；ratio 0 落基底墨色、
 * 1 落偏色，中间为线性过渡。ratio 越 [0,1]（含非有限值）钳回端点并置 [clamped]；
 * 插值结果通道再兜 0..255，越界同样记钳制。
 *
 * @property argb 混色后打包 ARGB。
 * @property mixRatio 钳制后混色比例（[0,1]）。
 * @property clamped 比例越界或任一通道被钳过。
 */
data class TintShadow(
    val argb: Int,
    val mixRatio: Double,
    val clamped: Boolean,
) {

    companion object {

        /**
         * 基底墨色（通常近黑投影）向 [tintArgb] 偏 [mixRatio]。
         * 透明度通道一同插值：投影本身的 alpha 不在这里抬升，叠合透明度归 [ShadowStats]。
         */
        fun tint(baseInk: Int, tintArgb: Int, mixRatio: Double): TintShadow {
            val ratioClamped = !mixRatio.isFinite() || mixRatio !in 0.0..1.0
            val safeRatio = when {
                !mixRatio.isFinite() -> if (mixRatio > 1.0) 1.0 else 0.0
                mixRatio < 0.0 -> 0.0
                mixRatio > 1.0 -> 1.0
                else -> mixRatio
            }

            val base = channelsOf(baseInk)
            val tint = channelsOf(tintArgb)
            val mixed = IntArray(4)
            var channelClamped = false
            for (i in 0..3) {
                val raw = base[i] + (tint[i] - base[i]) * safeRatio
                val rounded = raw.roundToInt()
                val clampedChannel = rounded.coerceIn(0, 255)
                if (clampedChannel != rounded) channelClamped = true
                mixed[i] = clampedChannel
            }

            val packed = (mixed[0] shl 24) or (mixed[1] shl 16) or (mixed[2] shl 8) or mixed[3]
            return TintShadow(
                argb = packed,
                mixRatio = safeRatio,
                clamped = ratioClamped || channelClamped,
            )
        }

        /** 拆 ARGB 为 [alpha, red, green, blue] 四通道。 */
        private fun channelsOf(argb: Int): IntArray = intArrayOf(
            (argb ushr 24) and 0xFF,
            (argb ushr 16) and 0xFF,
            (argb ushr 8) and 0xFF,
            argb and 0xFF,
        )
    }
}
