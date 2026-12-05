package io.legado.app.core.a2.quant2

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 数值量化纯计算内核：标量均匀量化、三维色均匀量化、位深降级、误差累计标注。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 口径：均匀量化把 0..255 切成 levels 个级，级代表值 rep(k) = round(k·255/(levels−1))；
 * 位深降级按位掩码保留每通道高 bits 位；误差一律记「原值 − 回代值」，便于上层累计失真。
 */
object Quant2 {

    /** 通道定义域上界。 */
    private const val CHANNEL_MAX = 255

    /**
     * 标量均匀量化到 levels 级。
     *
     * @param value 待量化标量（通道口径 0..255）
     * @param levels 级数，合法区间 [2, 256]
     */
    fun scalar(value: Int, levels: Int): ScalarQuant2 {
        if (levels < 2) {
            return ScalarQuant2(reconstructed = 0, level = 0, error = 0, mark = Quant2Mark2.INVALID)
        }
        val clamped = value < 0 || value > CHANNEL_MAX
        val v = value.coerceIn(0, CHANNEL_MAX)
        val level = nearestLevel(v, levels)
        val reconstructed = representative(level, levels)
        return ScalarQuant2(
            reconstructed = reconstructed,
            level = level,
            error = v - reconstructed,
            mark = if (clamped) Quant2Mark2.CLAMPED else Quant2Mark2.PLAIN,
        )
    }

    /** 单通道量化明细；供色量化内部复用，口径与 [scalar] 一致。 */
    private fun quantizeChannel(source: Int, levels: Int): ChannelOut2 {
        val level = nearestLevel(source, levels)
        val reconstructed = representative(level, levels)
        return ChannelOut2(source = source, level = level, reconstructed = reconstructed, error = source - reconstructed)
    }

    /**
     * 三维色均匀量化：R/G/B 三轴各自均匀量化，Alpha 原样保留。
     *
     * @param argb 原始 ARGB 整数
     * @param levels 每通道级数，合法区间 [2, 256]
     */
    fun quantizeColor(argb: Int, levels: Int): ArgbQuant2 {
        if (levels < 2) {
            return ArgbQuant2(argb, argb, emptyList(), Quant2Mark2.INVALID)
        }
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val ro = quantizeChannel(r, levels)
        val go = quantizeChannel(g, levels)
        val bo = quantizeChannel(b, levels)
        val outArgb = (a shl 24) or (ro.reconstructed shl 16) or (go.reconstructed shl 8) or bo.reconstructed
        return ArgbQuant2(
            argb = outArgb,
            sourceArgb = argb,
            channelErrors = listOf(ro.error, go.error, bo.error),
            mark = Quant2Mark2.PLAIN,
        )
    }

    /**
     * 位深降级：每通道只保留高 keptBits 位，低位清零。
     *
     * @param argb 原始 ARGB 整数
     * @param keptBits 保留高位位数，合法区间 [1, 8]
     */
    fun downgradeDepth(argb: Int, keptBits: Int): DepthDowngrade2 {
        if (keptBits < 1 || keptBits > 8) {
            return DepthDowngrade2(argb, argb, keptBits, emptyList(), Quant2Mark2.INVALID)
        }
        val mask = 0xFF shl (8 - keptBits)
        val a = (argb ushr 24) and 0xFF
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val r2 = r and mask
        val g2 = g and mask
        val b2 = b and mask
        val outArgb = (a shl 24) or (r2 shl 16) or (g2 shl 8) or b2
        return DepthDowngrade2(
            argb = outArgb,
            sourceArgb = argb,
            keptBits = keptBits,
            channelErrors = listOf(r - r2, g - g2, b - b2),
            mark = Quant2Mark2.PLAIN,
        )
    }

    /** 两色 RGB 通道绝对差之和（曼哈顿距离），用于累计量化失真对账。 */
    fun errorMagnitude(sourceArgb: Int, outArgb: Int): Int {
        val sr = (sourceArgb ushr 16) and 0xFF
        val sg = (sourceArgb ushr 8) and 0xFF
        val sb = sourceArgb and 0xFF
        val or = (outArgb ushr 16) and 0xFF
        val og = (outArgb ushr 8) and 0xFF
        val ob = outArgb and 0xFF
        return abs(sr - or) + abs(sg - og) + abs(sb - ob)
    }

    /** 批量色均匀量化；回执顺序与入参对齐。 */
    fun quantizeBatch(argbs: List<Int>, levels: Int): List<ArgbQuant2> =
        argbs.map { quantizeColor(it, levels) }

    /** 级号：就近落级，夹在定义域两端。 */
    private fun nearestLevel(v: Int, levels: Int): Int {
        val k = (v * (levels - 1) / CHANNEL_MAX.toDouble()).roundToInt()
        return k.coerceIn(0, levels - 1)
    }

    /** 级代表值：级中心回代到 0..255 刻度。 */
    private fun representative(level: Int, levels: Int): Int =
        (level * CHANNEL_MAX / (levels - 1).toDouble()).roundToInt().coerceIn(0, CHANNEL_MAX)
}
