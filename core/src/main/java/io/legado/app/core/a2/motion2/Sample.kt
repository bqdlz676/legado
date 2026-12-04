package io.legado.app.core.a2.motion2

/**
 * 单个采样点：进度、曲线输出值与越界标记。
 *
 * @param progress 采样进度（0..1 等距分布）
 * @param value 曲线输出值；回弹型可能落在 0..1 之外
 * @param overshoot 输出值越过 0..1；仅回弹型可能为 true
 */
data class SamplePoint(
    val progress: Double,
    val value: Double,
    val overshoot: Boolean,
)

/** 采样结论：有效采样序列与非法点数互斥。 */
sealed interface SampleOutcome {

    /**
     * 有效采样结果。
     *
     * @param points 等距采样点序列；首尾分别落在进度 0 与 1（单点采样除外）
     * @param overshootCount 输出越界的采样点数
     */
    data class Sampled(
        val points: List<SamplePoint>,
        val overshootCount: Int,
    ) : SampleOutcome

    /** 采样点数 <=0：无法布点，整条判 Invalid。 */
    data object Invalid : SampleOutcome
}

/**
 * 动效采样器：按进度等距布点，逐点取曲线值并标记回弹越界。
 *
 * 为什么采样与求值分开：曲线求值是纯函数，采样负责布点口径；上层做轨迹回放或
 * 曲线预览时可直接复用同一批点，不必每个调用方自己算进度间距。
 */
object MotionSampler {

    /**
     * 按曲线型布点采样。
     *
     * @param type 曲线型
     * @param points 采样点数；<=0 判 Invalid
     */
    fun sample(type: EaseType, points: Int): SampleOutcome {
        if (points <= 0) {
            return SampleOutcome.Invalid
        }
        val sampled = (0 until points).map { index ->
            val progress = if (points == 1) {
                // 单点没有间距可言，取中点作代表；避免除零，也不把唯一点钉在起点。
                0.5
            } else {
                index.toDouble() / (points - 1)
            }
            val value = Eases.curve(type, progress)
            val overshoot = value < 0.0 || value > 1.0
            SamplePoint(progress = progress, value = value, overshoot = overshoot)
        }
        return SampleOutcome.Sampled(
            points = sampled,
            overshootCount = sampled.count { it.overshoot },
        )
    }

    /**
     * 单进度求值；复用缓动求值器的钳制与标记口径。
     *
     * @param type 曲线型
     * @param progress 动画进度
     */
    fun sampleOne(type: EaseType, progress: Double): EaseEvaluation =
        Eases.evaluate(type, progress)
}
