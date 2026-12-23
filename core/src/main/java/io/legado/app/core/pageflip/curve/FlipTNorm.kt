package io.legado.app.core.pageflip.curve

/**
 * 进度归一化回执。
 *
 * @property progress 收口后的进度，恒在 [0,1]
 * @property clamped 原 t 越出 [0,1]、被夹回边界
 * @property illegalFallback 原 t 为 NaN / ±Inf，已非法兜底回落 0
 */
data class TNormResult(
    val progress: Double,
    val clamped: Boolean,
    val illegalFallback: Boolean,
)

/**
 * 翻页进度 t 收口：越界钳制 + 非法兜底。
 *
 * 〔为什么需要本件〕动画帧回调、手势插值都可能给出越界或脏值；进入曲线前统一收口，
 * 避免曲线外推出 [0,1] 的位移。
 *
 * 〔规则〕
 * - NaN / ±Inf：非法兜底为 0.0，标 [TNormResult.illegalFallback]（坏值不参与钳制比较）。
 * - t<0：钳到 0.0；t>1：钳到 1.0，标 [TNormResult.clamped]。
 * - 区间内原样带回。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同输入两次归一化回执一致。
 */
object FlipTNorm {

    /** 进度下界：翻页未起步。 */
    const val T_MIN: Double = 0.0

    /** 进度上界：翻页已落幅。 */
    const val T_MAX: Double = 1.0

    fun normalize(t: Double): TNormResult = when {
        // 非有限值先于大小比较判走：NaN 与任何数比较都为 false，不能漏兜底。
        !t.isFinite() -> TNormResult(T_MIN, clamped = false, illegalFallback = true)
        t < T_MIN -> TNormResult(T_MIN, clamped = true, illegalFallback = false)
        t > T_MAX -> TNormResult(T_MAX, clamped = true, illegalFallback = false)
        else -> TNormResult(t, clamped = false, illegalFallback = false)
    }
}
