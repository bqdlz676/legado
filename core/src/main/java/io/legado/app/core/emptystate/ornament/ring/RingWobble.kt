package io.legado.app.core.emptystate.ornament.ring

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 环边起伏：确定性正弦叠加（基波 + 二次谐波），相位由环序号决定；幅度有上限，
 * 且不超过环带半宽，避免起伏把环边挤出外环或与内环自交。
 */
object RingWobble {

    /** 起伏幅度上限（抽象像素）。 */
    const val MAX_AMPLITUDE: Int = 2

    /** 相位混淆常数（与随机源无关，仅做位混淆，可复现）。 */
    private const val MIX: Long = 0x9E3779B9L

    /** 环序号→确定性相位（度，0..359）；同序号同相位，两次编排不漂移。 */
    fun phase(ringIndex: Int): Int {
        var x = abs(ringIndex).toLong() and 0xFFFFFFFFL
        x = x * MIX
        x = x xor (x ushr 17)
        return ((x.toInt() % 360) + 360) % 360
    }

    /**
     * 安全幅度：取上限与环带半宽的较小值；环带 <2 时幅度 0，
     * 宁可不起伏也不让内外环边叠到一起。
     */
    fun amplitude(ringIndex: Int, outerRadius: Int, innerRadius: Int): Int {
        val outer = outerRadius.coerceAtLeast(1)
        val inner = innerRadius.coerceAtLeast(0).coerceAtMost(outer - 1)
        val band = outer - inner
        if (band < 2) return 0
        return MAX_AMPLITUDE.coerceAtMost(band / 2)
    }

    /**
     * 第 [ringIndex] 环在 [angleDeg] 处的起伏后半径；结果钳在 [innerRadius, outerRadius] 内，
     * 同环同角两次计算一致。
     */
    fun radiusAt(ringIndex: Int, outerRadius: Int, innerRadius: Int, angleDeg: Int): Int {
        val outer = outerRadius.coerceAtLeast(1)
        val inner = innerRadius.coerceAtLeast(0).coerceAtMost(outer - 1)
        val mid = (outer + inner) / 2
        val amp = amplitude(ringIndex, outer, inner)
        if (amp == 0) return mid
        val a = angleDeg * PI / 180
        val phaseRad = phase(ringIndex) * PI / 180
        val wave = sin(a + phaseRad) + 0.5 * sin(2 * a + phaseRad / 2)
        val offset = (amp * wave / 1.5).toInt()
        return (mid + offset).coerceIn(inner, outer)
    }
}
