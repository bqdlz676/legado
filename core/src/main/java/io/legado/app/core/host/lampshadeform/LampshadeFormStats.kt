package io.legado.app.core.host.lampshadeform

import kotlin.math.max
import kotlin.math.min

/**
 * 灯罩几何结果聚合：累计条数、成功率、遮光角/衰减率/均匀度均值与极差、错误码分布。
 * 为什么可变状态只放在 Stats：Host 保持无状态可重入，聚合职责单独收口，便于回放与测试对账。
 */
class LampshadeFormStats {

    private var total: Int = 0
    private var valid: Int = 0
    private var angleSum: Double = 0.0
    private var attenuationSum: Double = 0.0
    private var uniformitySum: Double = 0.0
    private var angleMin: Double = Double.POSITIVE_INFINITY
    private var angleMax: Double = Double.NEGATIVE_INFINITY
    private var uniformityMin: Double = Double.POSITIVE_INFINITY
    private var uniformityMax: Double = Double.NEGATIVE_INFINITY
    private val errorTally: MutableMap<Int, Int> = mutableMapOf()

    /** 记录一条结果；非法条目只进错误分布，不污染均值与极差。 */
    fun record(model: LampshadeFormModel) {
        total += 1
        if (model.isValid) {
            valid += 1
            angleSum += model.shieldingAngleDeg
            attenuationSum += model.attenuationRate
            uniformitySum += model.uniformity
            angleMin = min(angleMin, model.shieldingAngleDeg)
            angleMax = max(angleMax, model.shieldingAngleDeg)
            uniformityMin = min(uniformityMin, model.uniformity)
            uniformityMax = max(uniformityMax, model.uniformity)
        } else {
            errorTally[model.errorCode] = (errorTally[model.errorCode] ?: 0) + 1
        }
    }

    /** 指定错误码累计条数：供测试按口径断言某类非法输入的占比。 */
    fun errorCount(code: Int): Int = errorTally[code] ?: 0

    /** 非法条目总数：= total - valid，供测试断言失败占比，避免外部再做减法。 */
    fun invalidCount(): Int = total - valid

    /** 占比最高的错误码；无非法条目返回 0，便于上层定位最脏的输入类别。 */
    fun dominantErrorCode(): Int =
        errorTally.entries.maxByOrNull { it.value }?.key ?: 0

    /** 平均衰减率只读访问，避免调用方反复翻快照取同一字段。 */
    fun averageAttenuation(): Double = snapshot().avgAttenuation

    /** 合法条目数：= valid，供干净占比断言复用。 */
    fun validCount(): Int = valid

    /** 平均遮光角只读访问，避免重复翻快照取同一字段。 */
    fun averageAngleDeg(): Double = snapshot().avgAngleDeg

    /** 快照：导出不可变数据类，调用方拿不到内部累加器；空聚合时均值为 NaN、极差为 0。 */
    fun snapshot(): Snapshot = Snapshot(
        total = total,
        valid = valid,
        successRate = if (total == 0) 0.0 else valid.toDouble() / total,
        avgAngleDeg = if (valid == 0) Double.NaN else angleSum / valid,
        avgAttenuation = if (valid == 0) Double.NaN else attenuationSum / valid,
        avgUniformity = if (valid == 0) Double.NaN else uniformitySum / valid,
        angleRange = if (valid == 0) 0.0 else angleMax - angleMin,
        uniformityRange = if (valid == 0) 0.0 else uniformityMax - uniformityMin,
        errors = errorTally.toMap()
    )

    /** 聚合快照：字段只读，错误分布用 Map 拷贝，避免外部改回内部表。 */
    data class Snapshot(
        val total: Int,
        val valid: Int,
        val successRate: Double,
        val avgAngleDeg: Double,
        val avgAttenuation: Double,
        val avgUniformity: Double,
        val angleRange: Double,
        val uniformityRange: Double,
        val errors: Map<Int, Int>
    ) {
        companion object {
            /** 空聚合：供初始态与测试占位，字段全零/空表，不抛空指针。 */
            val Empty: Snapshot = Snapshot(
                total = 0,
                valid = 0,
                successRate = 0.0,
                avgAngleDeg = Double.NaN,
                avgAttenuation = Double.NaN,
                avgUniformity = Double.NaN,
                angleRange = 0.0,
                uniformityRange = 0.0,
                errors = emptyMap()
            )
        }
    }
}
