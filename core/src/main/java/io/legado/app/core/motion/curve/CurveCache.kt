package io.legado.app.core.motion.curve

/**
 * 缓动曲线采样表缓存：按入参采样数预计算 y 表，求值走表内线性插值。
 *
 * 〔为什么需要本件〕贝塞尔二分求参每帧每粒子都跑一遍有开销；预采样成表后，热路径只做
 * 下标定位与线性插值，采样数由调用方按精度 / 内存权衡传入。
 *
 * 〔确定性承诺〕表内容由曲线与采样数唯一决定；无随机源、无时钟、无可变全局。同一
 * [CurveCache] 两次 [evaluate] 必得同一结果。采样数 <2 收敛到 2。
 *
 * 〔分工边界〕本件只缓存与插值；不构造曲线、不消毒控制点。
 *
 * @property curve 被采样的缓动曲线
 * @property sampleCount 采样段数（表长 = 段数 + 1）
 */
class CurveCache(
    val curve: EaseCurve,
    sampleCount: Int,
) {

    private val sampleCount: Int = sampleCount.coerceAtLeast(MIN_SAMPLES)

    private val table: DoubleArray = DoubleArray(this.sampleCount + 1) { i ->
        curve.evaluate(i.toDouble() / this.sampleCount)
    }

    /**
     * 查表求值：t 夹回 [0,1]，在相邻采样点间线性插值。
     */
    fun evaluate(t: Double): Double {
        val tc = when {
            t.isNaN() -> return 0.0
            t <= 0.0 -> return 0.0
            t >= 1.0 -> return 1.0
            else -> t
        }
        val pos = tc * sampleCount
        val i = pos.toInt().coerceIn(0, sampleCount - 1)
        val frac = (pos - i).coerceIn(0.0, 1.0)
        return table[i] + (table[i + 1] - table[i]) * frac
    }

    companion object {
        /** 采样段数下限：至少两段才能插值。 */
        const val MIN_SAMPLES: Int = 2

        /** 构造缓存的工厂入口：采样数越界由 [CurveCache] 内部收敛。 */
        fun wrap(curve: EaseCurve, samples: Int): CurveCache = CurveCache(curve, samples)
    }
}
