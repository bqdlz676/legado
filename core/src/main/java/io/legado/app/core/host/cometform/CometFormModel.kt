package io.legado.app.core.host.cometform

/**
 * 观测采样点。
 * 为什么时刻用 Double 秒：本包只做纯数学拟合，不读系统钟，时刻由调用方以秒标度传入；
 * 方位角取 0–360 度，高度角取 -90–90 度，亮度为无量纲标度（越大越亮）。
 * 适用条件：入参合法性由 Host 统一校验，Model 仅作不可变载体。
 */
data class CometObservation(
    val t: Double,
    val azimuthDeg: Double,
    val altitudeDeg: Double,
    val brightness: Double
)

/**
 * 最小二乘线性拟合结果。
 * 为什么分轴拟合：方位角与高度角是两条独立的视线分量，各自对时刻回归，
 * 斜率描述漂移速率，截距描述 t=0 时的位置；残差均方根用于判断轨迹是否贴合直线。
 */
data class CometTrajectoryFit(
    val slopeAzimuth: Double,
    val interceptAzimuth: Double,
    val slopeAltitude: Double,
    val interceptAltitude: Double,
    val sampleCount: Int,
    val rmsResidual: Double
)

/**
 * 宿主对外状态。
 * 为什么错误也走 State：约定越界返回错误码而不抛异常，任何分支都给出确定对象，
 * 上层可直接匹配 Ready / Empty，不必包裹 try-catch。
 */
sealed class CometFormState {
    /** 成功或带错误码的分析结果；fit 在样本不足或时刻重合时为 null。 */
    data class Ready(
        val samples: List<CometObservation>,
        val fit: CometTrajectoryFit?,
        val peakBrightness: Double,
        val peakTime: Double,
        val visibleDuration: Double,
        val errorCode: Int,
        val message: String
    ) : CometFormState()

    /** 完全无可用输入时的兜底状态，字段由 Stats.Empty 对齐。 */
    data object Empty : CometFormState()
}

/** 宿主动作：仅承载入参，不含副作用与平台依赖。 */
sealed class CometFormAction {
    /** visibilityFloor 为可见亮度下限，低于该值的采样不计入可见时长。 */
    data class Analyze(val samples: List<CometObservation>, val visibilityFloor: Double) : CometFormAction()
}

/** 错误码集中写死，便于测试逐码断言，也避免上层用魔法数字比对。 */
object CometFormErrors {
    const val OK = 0
    const val EMPTY = 1
    const val SINGLE_POINT = 2
    const val NON_MONOTONIC_TIME = 3
    const val NON_FINITE = 4
    const val ANGLE_OUT_OF_RANGE = 5
}
