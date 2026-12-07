package io.legado.app.core.host.tideform

import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 单个水位观测样本。
 *
 * 为什么时刻用相对秒数而不是日期：形态分析（周期、振幅、相位）只关心时间差，
 * 相对坐标可以避免时区、闰年等无关变量；调用方负责把原始时间戳换算成秒。
 * level 单位为米，允许出现 NaN，表示该次观测缺测；缺测样本在 Host 层过滤，
 * 数据类本身不抛异常。
 */
data class WaterLevelSample(
    val time: Double,
    val level: Double
)

/**
 * 序列形态分析结果。
 *
 * 设计约定：errorCode 为 0 表示成功；非 0 时数值字段仍返回确定兜底值（0 或均值），
 * 调用方先判错误码再决定是否展示，禁止靠 try/catch 兜底，也不允许返回 null。
 * 错误码集中在 companion object，方便测试与调用方逐码对照。
 */
data class FormResult(
    val errorCode: Int,
    val errorMessage: String,
    val sampleCount: Int,
    val validCount: Int,
    val meanLevel: Double,
    val amplitudeM: Double,
    val periodSec: Double,
    val phaseOffsetRad: Double,
    val crestLevel: Double,
    val troughLevel: Double
) {
    companion object {
        /** 分析成功 */
        const val OK = 0

        /** 入参序列为空，没有任何样本可分析 */
        const val ERR_EMPTY = 1

        /** 有效样本只有一个，无法估计周期与振幅 */
        const val ERR_SINGLETON = 2

        /** 时刻序列不是单调不减，时间轴被打乱 */
        const val ERR_TIME_NOT_MONOTONE = 3

        /** 所有水位都是 NaN，没有有限值可参与计算 */
        const val ERR_ALL_NAN = 4

        /** 时刻本身非法：NaN、无穷大或负值 */
        const val ERR_BAD_TIME = 5

        /** 水位恒等，振幅为零，周期不存在（返回常量兜底，不判崩） */
        const val ERR_CONSTANT = 6

        /** 成功结果的统一兜底构造：错误路径复用同一套字段，避免字段缺失 */
        fun fallback(code: Int, message: String, sampleCount: Int, validCount: Int): FormResult {
            return FormResult(
                errorCode = code,
                errorMessage = message,
                sampleCount = sampleCount,
                validCount = validCount,
                meanLevel = 0.0,
                amplitudeM = 0.0,
                periodSec = 0.0,
                phaseOffsetRad = 0.0,
                crestLevel = 0.0,
                troughLevel = 0.0
            )
        }
    }
}

/**
 * 形态分析所需的原始校验结论。
 *
 * 为什么单独抽出来：Host 先做一遍纯校验得到此对象，再决定走成功路径还是错误路径，
 * 校验与计算分离后，测试可以分别覆盖“非法入参”和“正常计算”两条线。
 */
data class FormValidation(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val validSamples: List<WaterLevelSample>
)

/**
 * 判断一个水位值是否可参与有限值计算。
 *
 * 适用条件：NaN 表示缺测；正负无穷在水文序列里同样没有物理意义，一并视为无效。
 */
fun levelFinite(level: Double): Boolean {
    return level.isFinite() && !level.isNaN()
}
