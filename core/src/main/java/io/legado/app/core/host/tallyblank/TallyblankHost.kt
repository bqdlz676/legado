package io.legado.app.core.host.tallyblank

import kotlin.math.min
import kotlin.math.tan
import kotlin.math.toRadians

/**
 * 空态兜底 Host：六种病态输入分别走确定分支，全部产出非空有限对象。
 * 为什么每个分支先修数值再算几何：坏数值直接进三角与乘法会得到 NaN/Inf，
 * 必须先压回安全区间，派生面积与堆高才有确定值。
 * 适用条件：入参允许为 NaN、零、负、极巨、极微；本类不抛异常、不返回 null。
 */
class TallyblankHost {

    /** 主入口：按病态类别分派到对应兜底分支。 */
    fun resolve(input: BlankInput): BlankMeasure {
        return when (input.kind) {
            BlankKind.EMPTY_SIZE -> resolveEmptySize(input)
            BlankKind.ZERO_ANGLE -> resolveZeroAngle(input)
            BlankKind.NEGATIVE_CAPACITY -> resolveNegativeCapacity(input)
            BlankKind.ALL_NAN -> resolveAllNan(input)
            BlankKind.EXTREME_HUGE -> resolveHuge(input)
            BlankKind.EXTREME_TINY -> resolveTiny(input)
        }
    }

    /** 便捷入口：直接给类别与原始数值，省去包装对象。 */
    fun resolve(kind: BlankKind, lengthM: Double, widthM: Double, angleDeg: Double, capacityKg: Double): BlankMeasure {
        return resolve(BlankInput(kind, lengthM, widthM, angleDeg, capacityKg))
    }

    /** 批量兜底：逐条恢复，单条坏输入不影响其余条目，保持输入顺序输出。 */
    fun repairBatch(inputs: List<BlankInput>): List<BlankMeasure> {
        return inputs.map { resolve(it) }
    }

    /** 默认基准样例：全部取兜底常量，供空界面占位与对照测试使用。 */
    fun defaults(): BlankMeasure {
        return measure(
            BlankKind.ALL_NAN, BlankStatus.FALLBACK,
            DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_ANGLE, DEFAULT_CAPACITY,
            "默认基准样例"
        )
    }

    /** 类别中文名：把病态类别翻成短名，供占位文案与日志直接取用。 */
    fun labelOf(kind: BlankKind): String {
        return when (kind) {
            BlankKind.EMPTY_SIZE -> "空尺寸"
            BlankKind.ZERO_ANGLE -> "零锥角"
            BlankKind.NEGATIVE_CAPACITY -> "负容量"
            BlankKind.ALL_NAN -> "全非数"
            BlankKind.EXTREME_HUGE -> "极巨"
            BlankKind.EXTREME_TINY -> "极微"
        }
    }

    /**
     * 完整性复核：派生量非负且全部有限，供上层在落库前逐条再验一遍。
     * 为什么 Host 也留一份：Stats 的汇总复核面向批量，Host 这份面向单条兜底结果。
     */
    fun validate(m: BlankMeasure): Boolean {
        val finite = listOf(
            m.lengthM, m.widthM, m.angleDeg, m.capacityKg,
            m.floorAreaM2, m.pileHeightM
        ).all { isFinite(it) }
        return finite && m.floorAreaM2 >= 0.0 && m.pileHeightM >= 0.0
    }

    /** 空尺寸：长宽缺失或非正时回退默认，其余有效项保留。 */
    private fun resolveEmptySize(input: BlankInput): BlankMeasure {
        val length = positiveOr(input.lengthM, DEFAULT_LENGTH)
        val width = positiveOr(input.widthM, DEFAULT_WIDTH)
        val angle = validAngleOr(input.angleDeg, DEFAULT_ANGLE)
        val capacity = positiveOr(input.capacityKg, DEFAULT_CAPACITY)
        return measure(
            BlankKind.EMPTY_SIZE, BlankStatus.FALLBACK,
            length, width, angle, capacity,
            "长宽缺失，按默认仓廒尺寸重建"
        )
    }

    /** 零锥角：角度无效压回默认三十度，尺寸与容量保留有效值。 */
    private fun resolveZeroAngle(input: BlankInput): BlankMeasure {
        val length = positiveOr(input.lengthM, DEFAULT_LENGTH)
        val width = positiveOr(input.widthM, DEFAULT_WIDTH)
        val angle = validAngleOr(input.angleDeg, DEFAULT_ANGLE)
        val capacity = positiveOr(input.capacityKg, DEFAULT_CAPACITY)
        return measure(
            BlankKind.ZERO_ANGLE, BlankStatus.CLAMPED,
            length, width, angle, capacity,
            "锥角无效，压回默认休止角三十度"
        )
    }

    /** 负容量：容量为负回退默认容量，不把负值取绝对值充账面。 */
    private fun resolveNegativeCapacity(input: BlankInput): BlankMeasure {
        val length = positiveOr(input.lengthM, DEFAULT_LENGTH)
        val width = positiveOr(input.widthM, DEFAULT_WIDTH)
        val angle = validAngleOr(input.angleDeg, DEFAULT_ANGLE)
        val capacity = positiveOr(input.capacityKg, DEFAULT_CAPACITY)
        return measure(
            BlankKind.NEGATIVE_CAPACITY, BlankStatus.CLAMPED,
            length, width, angle, capacity,
            "容量为负，回退默认容量并保留其余有效项"
        )
    }

    /** 全 NaN：所有数值都不可用，整套取默认值重建。 */
    private fun resolveAllNan(input: BlankInput): BlankMeasure {
        return measure(
            BlankKind.ALL_NAN, BlankStatus.FALLBACK,
            DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_ANGLE, DEFAULT_CAPACITY,
            "全部数值为 NaN 或无穷，整套默认值重建"
        )
    }

    /** 极巨：超阈值的尺寸与容量压回安全上限，角度单独校验。 */
    private fun resolveHuge(input: BlankInput): BlankMeasure {
        val length = clampHugeDim(input.lengthM, DEFAULT_LENGTH)
        val width = clampHugeDim(input.widthM, DEFAULT_WIDTH)
        val angle = validAngleOr(input.angleDeg, DEFAULT_ANGLE)
        val capacity = clampHugeCapacity(input.capacityKg, DEFAULT_CAPACITY)
        return measure(
            BlankKind.EXTREME_HUGE, BlankStatus.CLAMPED,
            length, width, angle, capacity,
            "数值极巨，压回安全上限以内"
        )
    }

    /** 极微：低于阈值的尺度抬到最小可用值，容量回退默认。 */
    private fun resolveTiny(input: BlankInput): BlankMeasure {
        val length = clampTinyDim(input.lengthM, DEFAULT_LENGTH)
        val width = clampTinyDim(input.widthM, DEFAULT_WIDTH)
        val angle = validAngleOr(input.angleDeg, DEFAULT_ANGLE)
        val capacity = clampTinyCapacity(input.capacityKg, DEFAULT_CAPACITY)
        return measure(
            BlankKind.EXTREME_TINY, BlankStatus.CLAMPED,
            length, width, angle, capacity,
            "数值极微，抬到最小可用尺度"
        )
    }

    /** 派生几何：面积为长乘宽，堆高由短边一半乘休止角正切。 */
    private fun measure(
        kind: BlankKind,
        status: BlankStatus,
        length: Double,
        width: Double,
        angle: Double,
        capacity: Double,
        note: String
    ): BlankMeasure {
        val area = length * width
        val height = min(length, width) / 2.0 * tan(toRadians(angle))
        return BlankMeasure(
            kind = kind,
            status = status,
            lengthM = length,
            widthM = width,
            angleDeg = angle,
            capacityKg = capacity,
            floorAreaM2 = area,
            pileHeightM = height,
            note = note
        )
    }

    /** 正数兜底：非有限或非正时取默认值。 */
    private fun positiveOr(value: Double, fallback: Double): Double {
        return if (isFinite(value) && value > 0.0) value else fallback
    }

    /** 角度兜底：必须落在 (0, 90) 开区间，否则取默认角。 */
    private fun validAngleOr(value: Double, fallback: Double): Double {
        return if (isFinite(value) && value > 0.0 && value < 90.0) value else fallback
    }

    /** 极巨尺寸：非有限取默认，超阈值压到上限，其余保留。 */
    private fun clampHugeDim(value: Double, fallback: Double): Double {
        if (!isFinite(value)) return fallback
        if (value > HUGE_THRESHOLD) return HUGE_DIM
        return if (value > 0.0) value else fallback
    }

    /** 极巨容量：非有限取默认，超阈值压到容量上限。 */
    private fun clampHugeCapacity(value: Double, fallback: Double): Double {
        if (!isFinite(value)) return fallback
        if (value > HUGE_THRESHOLD) return HUGE_CAPACITY
        return if (value > 0.0) value else fallback
    }

    /** 极微尺寸：非有限取默认，低于阈值抬到最小尺度。 */
    private fun clampTinyDim(value: Double, fallback: Double): Double {
        if (!isFinite(value)) return fallback
        if (value > 0.0 && value < TINY_THRESHOLD) return TINY_DIM
        return if (value > 0.0) value else fallback
    }

    /** 极微容量：非有限或低于阈值都回退默认容量。 */
    private fun clampTinyCapacity(value: Double, fallback: Double): Double {
        if (!isFinite(value)) return fallback
        return if (value > 0.0 && value < TINY_THRESHOLD) fallback else value
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }
}
