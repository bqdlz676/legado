package io.legado.app.core.pageflip.curve

import kotlin.math.abs

/**
 * 曲线求值回执。
 *
 * @property y 收口后的位移，恒在 [0,1]
 * @property clamped 映射结果越出 [0,1]、被夹回边界
 * @property fallback 曲线返回非有限值（NaN / ±Inf），已回落 [FlipCurvePreset.SILK_WAVE]
 */
data class GuardResult(
    val y: Double,
    val clamped: Boolean,
    val fallback: Boolean,
)

/**
 * 缓动端点契约回执。
 *
 * @property startZero 起点位移为 0 且起点斜率为 0
 * @property endZero 终点位移为 1 且终点斜率为 0
 * @property finiteAtEnds 两端映射值均为有限值
 */
data class EndpointReport(
    val startZero: Boolean,
    val endZero: Boolean,
    val finiteAtEnds: Boolean,
)

/**
 * 曲线求值守卫：先归一化 t，再求值；坏值回落、越界夹取，并可回查端点契约。
 *
 * 〔为什么需要本件〕自实现曲线可能返回越界或脏值；本件在进入渲染前统一收口，不把
 * 坏位移带进翻页帧。
 *
 * 〔分工边界〕本件只收口与回查；不构造曲线、不采样缓存。端点斜率由曲线自报解析值。
 */
object FlipCurveGuard {

    /** 端点斜率容差：解析零点附近的数值噪声视为 0。 */
    const val SLOPE_EPS: Double = 1e-9

    /** 求值：t 经 [FlipTNorm] 收口；非有限映射回落正弦预设，结果夹回 [0,1]。 */
    fun evaluate(ease: FlipEase, t: Double): GuardResult {
        val tn = FlipTNorm.normalize(t)
        val raw = ease.map(tn.progress)
        if (!raw.isFinite()) {
            // 整条映射坏值：换最柔的一档重算，避免把 NaN 传进渲染层。
            val fb = FlipCurvePreset.SILK_WAVE.ease.map(tn.progress)
            val y = fb.coerceIn(FlipTNorm.T_MIN, FlipTNorm.T_MAX)
            return GuardResult(y, clamped = false, fallback = true)
        }
        val y = raw.coerceIn(FlipTNorm.T_MIN, FlipTNorm.T_MAX)
        return GuardResult(y, clamped = y != raw, fallback = false)
    }

    /** 回查端点契约：起止位移、起止斜率是否满足「速度为 0」。 */
    fun endpoints(ease: FlipEase): EndpointReport {
        val y0 = ease.map(FlipTNorm.T_MIN)
        val y1 = ease.map(FlipTNorm.T_MAX)
        val finite = y0.isFinite() && y1.isFinite()
        val startZero = finite && y0 == FlipTNorm.T_MIN &&
            abs(ease.slopeAt(FlipTNorm.T_MIN)) <= SLOPE_EPS
        val endZero = finite && y1 == FlipTNorm.T_MAX &&
            abs(ease.slopeAt(FlipTNorm.T_MAX)) <= SLOPE_EPS
        return EndpointReport(startZero = startZero, endZero = endZero, finiteAtEnds = finite)
    }
}
