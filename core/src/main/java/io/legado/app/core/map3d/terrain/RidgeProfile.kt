package io.legado.app.core.map3d.terrain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

/**
 * 山脊衰减曲线档位（纯 JVM 枚举）。
 *
 * - [LINEAR]：线性回落，距离过半高度减半，坡形宽缓。
 * - [EXPONENTIAL]：指数回落，峰尖锐、两侧快速压平，近景山脊用。
 * - [COSINE]：余弦鼓包，中段饱满、两端平滑收零，山脊主线用。
 */
enum class RidgeDecay { LINEAR, EXPONENTIAL, COSINE }

/**
 * 山脊剖面：隆起高度随距峰心距离的衰减曲线（不可变快照）。
 *
 * @param peakHeight 峰心隆起幅度（与高度场高程同单位）
 * @param halfRadius 衰减半径（度或归一化距离，与调用方口径一致）；距离 ≥ 半径时曲线收零
 * @param decay 衰减档位曲线
 *
 * 口径：距离先钳到非负；半径非有限 / ≤0 时剖面恒零（不造除零曲线）；输出高度不低于 0。
 */
data class RidgeProfile(
    val peakHeight: Double,
    val halfRadius: Double,
    val decay: RidgeDecay,
) {

    /** 距峰心 [distance]（与半径同单位）处的隆起高度。 */
    fun heightAt(distance: Double): Double {
        if (!peakHeight.isFinite()) return 0.0
        if (!halfRadius.isFinite() || halfRadius <= 0.0) return 0.0
        val d = if (distance.isFinite()) distance.coerceAtLeast(0.0) else halfRadius
        val q = (d / halfRadius).coerceIn(0.0, 1.0)
        val factor = when (decay) {
            // 线性：1 → 0
            RidgeDecay.LINEAR -> 1.0 - q
            // 指数：q=1 处降到 e^-3 ≈ 0.05，留薄脊不归零到负
            RidgeDecay.EXPONENTIAL -> exp(-EXPONENTIAL_STEEPNESS * q)
            // 余弦鼓包：1 → 0，两端平滑
            RidgeDecay.COSINE -> 0.5 * (1.0 + cos(PI * q))
        }
        return (peakHeight * factor).coerceAtLeast(0.0)
    }

    companion object {

        /** 指数衰减陡度：q=1 时乘 e^-3。 */
        const val EXPONENTIAL_STEEPNESS: Double = 3.0

        /** 档位预设一：尖峰（指数衰减）。 */
        val SHARP: RidgeProfile = RidgeProfile(1.0, 1.0, RidgeDecay.EXPONENTIAL)

        /** 档位预设二：缓坡（线性衰减）。 */
        val SLOPE: RidgeProfile = RidgeProfile(1.0, 1.0, RidgeDecay.LINEAR)

        /** 档位预设三：圆脊（余弦衰减）。 */
        val RIDGE: RidgeProfile = RidgeProfile(1.0, 1.0, RidgeDecay.COSINE)
    }
}
