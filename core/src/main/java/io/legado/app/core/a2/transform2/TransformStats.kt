package io.legado.app.core.a2.transform2

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 变换画像只读快照。
 *
 * @param transformCount 变换上报总次数（仿射与极坐标合计）
 * @param singularCount 退化不可逆（singular）次数
 * @param wrappedCount 角度越界归一（wrapped）次数
 * @param flippedCount 极径负翻转（flipped）次数
 * @param originCount 原点无方向（origin）次数
 * @param invalidCount 判非法兜底次数
 * @param avgScaleRatio 平均线性缩放比；无仿射记录为 0，不除零
 */
data class TransformStats(
    val transformCount: Long,
    val singularCount: Long,
    val wrappedCount: Long,
    val flippedCount: Long,
    val originCount: Long,
    val invalidCount: Long,
    val avgScaleRatio: Double,
) {
    companion object {
        /** 空基线：计数归零、缩放比 0。 */
        val Empty: TransformStats = TransformStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 变换累加器：仿射与极坐标结果分别入账，就地递增后取快照冻结一帧。
 *
 * 为什么缩放比按行列式开方：行列式是面积缩放比，开方才回到线性缩放口径，
 * 与 scale(sx, sy) 的几何意义对齐；奇异矩阵不参与平均，避免 0 拉低正常趋势。
 * 分母只取仿射记录数：极坐标点不带缩放信息，混入会把比值摊薄。
 */
class TransformStatsRecorder {

    private var transformCount = 0L
    private var affineCount = 0L
    private var singularCount = 0L
    private var wrappedCount = 0L
    private var flippedCount = 0L
    private var originCount = 0L
    private var invalidCount = 0L
    private var ratioSum = 0.0

    /** 上报一条仿射变换：累计次数、退化/越界标记与线性缩放比。 */
    fun recordAffine(t: AffineTransform) {
        transformCount++
        affineCount++
        if (t.singular) singularCount++
        if (t.wrapped) wrappedCount++
        if (!t.singular) ratioSum += sqrt(abs(t.determinant))
    }

    /** 上报一条极坐标结果：累计翻转/原点/非法痕迹。 */
    fun recordPolar(p: PolarPoint) {
        transformCount++
        if (p.flipped) flippedCount++
        if (p.origin) originCount++
        if (p.invalid) invalidCount++
    }

    /** 取当前计数只读快照；平均缩放比按仿射记录摊，无记录返 0。 */
    fun snapshot(): TransformStats {
        val avg = if (affineCount == 0L) 0.0 else ratioSum / affineCount
        return TransformStats(
            transformCount = transformCount,
            singularCount = singularCount,
            wrappedCount = wrappedCount,
            flippedCount = flippedCount,
            originCount = originCount,
            invalidCount = invalidCount,
            avgScaleRatio = avg,
        )
    }
}
