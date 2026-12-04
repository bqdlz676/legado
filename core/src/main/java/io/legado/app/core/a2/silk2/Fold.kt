package io.legado.app.core.a2.silk2

import kotlin.math.PI
import kotlin.math.sin

/**
 * 单条褶皱起伏结果。
 *
 * @param amplitude 起伏幅度；负幅判非法并取 0（褶皱不能向布面下凹成负幅）
 * @param period 起伏周期；非正无法成波，按非法平展兜底
 * @param foldedAngle 折叠角（度）；超 180° 按最大合法角截断
 * @param overlap 折叠角超过 180° 的留痕：折面互相压叠
 * @param invalid 幅度为负，或周期非正
 */
data class FoldResult(
    val amplitude: Double,
    val period: Double,
    val foldedAngle: Double,
    val overlap: Boolean,
    val invalid: Boolean,
) {

    /**
     * 沿折线位置 [x] 的正弦起伏高度。
     *
     * 为什么起伏函数挂在结果上而不是分析器上：上层只持有快照帧，不必再回查周期与幅度，
     * 重绘时按位置取高度即可；非法件恒平展 0，避免上层再判一次。
     */
    fun reliefAt(x: Double): Double {
        if (invalid || period <= 0.0) return 0.0
        return amplitude * sin(2.0 * PI * x / period)
    }
}

/**
 * 褶皱起伏生成器：沿一条折线叠正弦波纹，并折算折叠角。
 *
 * 折叠角超过 180° 在物理上只能是两层相叠，继续放大会把角度口径顶穿，故截断到上限
 * 并留 overlap 痕，而不是原样收下越界角度。
 */
object Fold {

    /** 折叠合法角上限：折面压回自身即超平折，再大只能算叠层。 */
    const val MAX_ANGLE_DEG: Double = 180.0

    /**
     * 生成一条褶皱。
     *
     * 口径：幅度为负判 invalid 并取 0；周期 ≤0 判 invalid 平展；
     * 折叠角 >180° 标 overlap 并截到 180°，负角度截到 0。
     */
    fun crease(amplitude: Double, period: Double, foldAngleDeg: Double): FoldResult {
        val invalid = amplitude < 0.0 || period <= 0.0
        val safeAmplitude = if (amplitude < 0.0) 0.0 else amplitude
        val angleOver = foldAngleDeg > MAX_ANGLE_DEG
        val safeAngle = foldAngleDeg.coerceIn(0.0, MAX_ANGLE_DEG)
        return FoldResult(
            amplitude = safeAmplitude,
            period = period,
            foldedAngle = safeAngle,
            overlap = angleOver,
            invalid = invalid,
        )
    }
}
