package io.legado.app.core.a2.relativity2

/** 真空光速（m/s）；洛伦兹因子以 β = v/c 计算。 */
const val SPEED_OF_LIGHT: Double = 299792458.0

/**
 * 洛伦兹因子回执。
 *
 * @param gamma 洛伦兹因子 γ = 1 / sqrt(1 − β²)；invalid 时为 NaN
 * @param clamped 速度为负，已截到 0（γ 取 1）
 * @param invalid 速度非有限量或达到 / 超过光速，物理上不可算
 */
data class LorentzResult(
    val gamma: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 洛伦兹因子与狭义相对论基础换算。
 *
 * 为什么只收惯性系平直时空公式：本件是对照口径，不做加速度变换与广义相对论修正；
 * 速度达到光速时 γ 发散，直接判 invalid，不回一个看似正常的大数。
 */
object Lorentz {

    /** 由速度 [speed]（m/s）求洛伦兹因子；负速度截到 0，≥c 判 invalid。 */
    fun gamma(speed: Double): LorentzResult {
        if (speed.isNaN() || speed.isInfinite()) {
            return LorentzResult(Double.NaN, clamped = false, invalid = true)
        }
        if (speed < 0.0) {
            return LorentzResult(gamma = 1.0, clamped = true, invalid = false)
        }
        val beta = speed / SPEED_OF_LIGHT
        if (beta >= 1.0) {
            return LorentzResult(Double.NaN, clamped = false, invalid = true)
        }
        val gamma = 1.0 / Math.sqrt(1.0 - beta * beta)
        return LorentzResult(gamma = gamma, clamped = false, invalid = false)
    }
}

/**
 * 时间膨胀回执：运动钟的固有时短于坐标时。
 *
 * @param properTime 运动钟经历的固有时 τ
 * @param coordinateTime 静止参考系经历的坐标时 t
 * @param gamma 本次所用洛伦兹因子
 * @param invalid 速度或时间输入不可信
 */
data class TimeDilationResult(
    val properTime: Double,
    val coordinateTime: Double,
    val gamma: Double,
    val invalid: Boolean,
)

/** 时间膨胀：固有时 τ = t / γ。 */
object TimeDilation {

    /** 坐标时 [coordinateTime] 内、以 [speed] 运动的钟所经历的固有时。 */
    fun dilate(coordinateTime: Double, speed: Double): TimeDilationResult {
        val lorentz = Lorentz.gamma(speed)
        if (coordinateTime.isNaN() || coordinateTime.isInfinite() || lorentz.invalid) {
            return TimeDilationResult(Double.NaN, coordinateTime, gamma = Double.NaN, invalid = true)
        }
        val proper = coordinateTime / lorentz.gamma
        return TimeDilationResult(
            properTime = proper,
            coordinateTime = coordinateTime,
            gamma = lorentz.gamma,
            invalid = false,
        )
    }
}

/**
 * 长度收缩回执：沿运动方向的静长收缩为 L = L0 / γ。
 *
 * @param properLength 静止参考系中的固有长度
 * @param contractedLength 运动方向测得的收缩长度
 * @param gamma 本次所用洛伦兹因子
 * @param invalid 速度或长度输入不可信
 */
data class LengthResult(
    val properLength: Double,
    val contractedLength: Double,
    val gamma: Double,
    val invalid: Boolean,
)

/** 长度收缩：只收沿运动方向的一维长度，横向尺寸不收缩。 */
object LengthContraction {

    /** 固有长度 [properLength] 在速度 [speed] 下的收缩长度。 */
    fun contract(properLength: Double, speed: Double): LengthResult {
        val lorentz = Lorentz.gamma(speed)
        if (properLength.isNaN() || properLength.isInfinite() || properLength < 0.0 || lorentz.invalid) {
            return LengthResult(properLength, Double.NaN, gamma = Double.NaN, invalid = true)
        }
        val contracted = properLength / lorentz.gamma
        return LengthResult(
            properLength = properLength,
            contractedLength = contracted,
            gamma = lorentz.gamma,
            invalid = false,
        )
    }
}
