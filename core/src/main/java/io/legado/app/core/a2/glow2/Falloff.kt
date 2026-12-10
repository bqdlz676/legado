package io.legado.app.core.a2.glow2

import kotlin.math.exp

/**
 * 辉光衰减分段结果。
 *
 * @param factor 衰减后亮度系数（0..peak）；非法半径时为 0
 * @param radius 实际生效半径；非法半径时回 0
 * @param invalid 半径 ≤0 判非法，不参与衰减
 * @param band 分段：0 核心 / 1 内晕 / 2 外晕；非法为 -1
 */
data class FalloffResult(
    val factor: Double,
    val radius: Double,
    val invalid: Boolean,
    val band: Int,
)

/**
 * 暖金辉光距离衰减：核心 / 内晕 / 外晕三段，平方反比与指数尾部混合。
 *
 * 为什么三段而不是一条曲线：近心处要一团收得住的亮核，中段靠平方反比压住
 * 亮度梯度，远段交给指数尾部慢慢散开；单条公式要么核心糊成死白，要么外晕
 * 收得太快没有绒光感。
 */
object Falloff {

    const val BAND_CORE = 0
    const val BAND_INNER = 1
    const val BAND_OUTER = 2

    /** 核心段占半径比例：核心之外才进入内晕混合。 */
    private const val CORE_RATIO = 0.25

    /** 外晕相对半径的延伸倍数：超出此距离辉光归零。 */
    private const val OUTER_RATIO = 2.0

    /** 内晕段平方反比权重；余下权重给指数尾部，避免中段衰减过硬。 */
    private const val INNER_INVERSE_WEIGHT = 0.5

    /** 指数尾部陡度：越大外晕收得越紧。 */
    private const val TAIL_DECAY = 3.0

    /**
     * 按到光源中心的距离求衰减系数。
     *
     * @param distance 距离中心的像素距离；负值按 0 处理
     * @param radius 辉光半径；≤0 判 invalid
     * @param peak 中心峰值亮度，钳在 0..1
     */
    fun evaluate(distance: Double, radius: Double, peak: Double = 1.0): FalloffResult {
        // 半径非法直接出空结果：衰减公式拿不到合法尺度，不能硬算
        if (radius <= 0.0) {
            return FalloffResult(0.0, 0.0, invalid = true, band = -1)
        }
        val d = if (distance < 0.0) 0.0 else distance
        val p = peak.coerceIn(0.0, 1.0)
        // r=0 是平方反比的除零点：近心处直接返峰值，不进 1/d 分母
        if (d == 0.0) {
            return FalloffResult(p, radius, invalid = false, band = BAND_CORE)
        }

        val coreR = radius * CORE_RATIO
        val outerR = radius * OUTER_RATIO
        return when {
            d <= coreR -> {
                // 核心段：归一化距离的平方反比，近心仍留少量回落，避免一团死白
                val t = d / coreR
                val inverse = 1.0 / (1.0 + t * t)
                FalloffResult(p * inverse, radius, invalid = false, band = BAND_CORE)
            }
            d <= radius -> {
                // 内晕段：平方反比与指数尾部按权重混合，梯度柔而不塌
                val t = d / radius
                val inverse = 1.0 / (1.0 + t * t)
                val expTail = exp(-TAIL_DECAY * t)
                val blend = INNER_INVERSE_WEIGHT * inverse + (1.0 - INNER_INVERSE_WEIGHT) * expTail
                FalloffResult(p * blend, radius, invalid = false, band = BAND_INNER)
            }
            d <= outerR -> {
                // 外晕段：纯指数长尾，从内晕边界因子接续回落，避免边界处因子反跳抬升。
                val boundaryInverse = 1.0 / (1.0 + 1.0)
                val boundaryExp = exp(-TAIL_DECAY)
                val boundary = INNER_INVERSE_WEIGHT * boundaryInverse +
                    (1.0 - INNER_INVERSE_WEIGHT) * boundaryExp
                val tail = exp(-TAIL_DECAY * (d - radius) / radius)
                FalloffResult(p * boundary * tail, radius, invalid = false, band = BAND_OUTER)
            }
            else -> FalloffResult(0.0, radius, invalid = false, band = BAND_OUTER)
        }
    }
}
