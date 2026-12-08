package io.legado.app.core.host.granaryblank

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tan

/**
 * 仓廪空态主持者：先分流六种失实类别，再按类别给出修复或占位取值。
 * 分流顺序写死为「非有限 → 负尺寸 → 空尺寸 → 零刃角 → 极巨 → 极微 → 正常」，
 * 顺序即优先级：一条记录同时踩中多种失实时，只归最先命中的类别，保证口径唯一。
 */
class GranaryBlankHost {

    /** 分流主入口：只判类别，不做修复；写死优先级保证一条记录同时踩中多种失实时口径唯一，测试按此次序断言。 */
    fun classify(input: GranaryBlankInput): GranaryBlankKind {
        val allNonFinite = !isFinite(input.lengthMm) || !isFinite(input.widthMm) || !isFinite(input.edgeAngleDeg)
        if (allNonFinite) return GranaryBlankKind.ALL_NAN

        val negative = input.lengthMm < 0.0 || input.widthMm < 0.0
        if (negative) return GranaryBlankKind.NEGATIVE_SIZE

        val emptySize = input.lengthMm == 0.0 && input.widthMm == 0.0
        if (emptySize) return GranaryBlankKind.EMPTY_SIZE

        val zeroAngle = input.edgeAngleDeg == 0.0
        if (zeroAngle) return GranaryBlankKind.ZERO_ANGLE

        val huge = input.lengthMm >= GranaryBlankRange.HUGE_THRESHOLD ||
            input.widthMm >= GranaryBlankRange.HUGE_THRESHOLD ||
            input.edgeAngleDeg >= GranaryBlankRange.HUGE_THRESHOLD
        if (huge) return GranaryBlankKind.HUGE

        val tiny = positiveAndTiny(input.lengthMm) || positiveAndTiny(input.widthMm) ||
            positiveAndTiny(input.edgeAngleDeg)
        if (tiny) return GranaryBlankKind.TINY

        return GranaryBlankKind.NORMAL
    }

    /**
     * 兜底主入口：按类别产出确定结果。
     * 可修复类别夹回默认量程；负尺寸不可几何修复，落零值占位并留痕原输入。
     */
    fun resolve(input: GranaryBlankInput): GranaryBlankResult {
        return when (classify(input)) {
            GranaryBlankKind.ALL_NAN -> resolveAllNan(input)
            GranaryBlankKind.NEGATIVE_SIZE -> resolveNegative(input)
            GranaryBlankKind.EMPTY_SIZE -> resolveEmpty(input)
            GranaryBlankKind.ZERO_ANGLE -> resolveZeroAngle(input)
            GranaryBlankKind.HUGE -> resolveHuge(input)
            GranaryBlankKind.TINY -> resolveTiny(input)
            GranaryBlankKind.NORMAL -> resolveNormal(input)
        }
    }

    /** 批量兜底：逐条独立处理，单条失实不影响其余记录。 */
    fun resolveAll(inputs: List<GranaryBlankInput>): List<GranaryBlankResult> {
        return inputs.map { resolve(it) }
    }

    /** 非有限：三项任一脱失，直接回填默认器形并标记已修复。 */
    private fun resolveAllNan(input: GranaryBlankInput): GranaryBlankResult {
        val safe = computeSafe(
            GranaryBlankRange.DEFAULT_LENGTH,
            GranaryBlankRange.DEFAULT_WIDTH,
            GranaryBlankRange.DEFAULT_ANGLE
        )
        return GranaryBlankResult(
            kind = GranaryBlankKind.ALL_NAN,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = GranaryBlankRange.DEFAULT_LENGTH,
            repairedWidthMm = GranaryBlankRange.DEFAULT_WIDTH,
            repairedAngleDeg = GranaryBlankRange.DEFAULT_ANGLE,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = true,
            note = "三项脱失，已回填默认器形"
        )
    }

    /** 负尺寸：几何不可成立，不做符号翻转，落零值占位等待人工返修。 */
    private fun resolveNegative(input: GranaryBlankInput): GranaryBlankResult {
        return GranaryBlankResult(
            kind = GranaryBlankKind.NEGATIVE_SIZE,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = 0.0,
            repairedWidthMm = 0.0,
            repairedAngleDeg = 0.0,
            safeDepthMm = 0.0,
            safeResistance = 0.0,
            safeWear = 0.0,
            repaired = false,
            note = "尺寸为负，不可修复，落零值占位"
        )
    }

    /** 空尺寸：长宽补默认值；刃角有限则保留，否则补默认角。 */
    private fun resolveEmpty(input: GranaryBlankInput): GranaryBlankResult {
        val angle = if (isFinite(input.edgeAngleDeg) && input.edgeAngleDeg > 0.0) {
            input.edgeAngleDeg
        } else {
            GranaryBlankRange.DEFAULT_ANGLE
        }
        val safe = computeSafe(GranaryBlankRange.DEFAULT_LENGTH, GranaryBlankRange.DEFAULT_WIDTH, angle)
        return GranaryBlankResult(
            kind = GranaryBlankKind.EMPTY_SIZE,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = GranaryBlankRange.DEFAULT_LENGTH,
            repairedWidthMm = GranaryBlankRange.DEFAULT_WIDTH,
            repairedAngleDeg = angle,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = true,
            note = "尺寸缺失，已补默认长宽"
        )
    }

    /** 零刃角：楔角补到最小可用角；尺寸有限为正则保留，否则补默认。 */
    private fun resolveZeroAngle(input: GranaryBlankInput): GranaryBlankResult {
        val length = if (isFinite(input.lengthMm) && input.lengthMm > 0.0) {
            input.lengthMm
        } else {
            GranaryBlankRange.DEFAULT_LENGTH
        }
        val width = if (isFinite(input.widthMm) && input.widthMm > 0.0) {
            input.widthMm
        } else {
            GranaryBlankRange.DEFAULT_WIDTH
        }
        val safe = computeSafe(length, width, GranaryBlankRange.MIN_ANGLE_DEG)
        return GranaryBlankResult(
            kind = GranaryBlankKind.ZERO_ANGLE,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = length,
            repairedWidthMm = width,
            repairedAngleDeg = GranaryBlankRange.MIN_ANGLE_DEG,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = true,
            note = "刃角为零，已补最小楔角"
        )
    }

    /** 极巨：尺寸与刃角统一夹回量程上限，防止成算溢出。 */
    private fun resolveHuge(input: GranaryBlankInput): GranaryBlankResult {
        val length = clampLength(input.lengthMm)
        val width = clampLength(input.widthMm)
        val angle = clampAngle(input.edgeAngleDeg)
        val safe = computeSafe(length, width, angle)
        return GranaryBlankResult(
            kind = GranaryBlankKind.HUGE,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = length,
            repairedWidthMm = width,
            repairedAngleDeg = angle,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = true,
            note = "数值极巨，已夹回量程上限"
        )
    }

    /** 极微：正值过小，抬到量程下限，避免分母与压强趋零发散。 */
    private fun resolveTiny(input: GranaryBlankInput): GranaryBlankResult {
        val length = floorToMin(input.lengthMm, GranaryBlankRange.MIN_MM, GranaryBlankRange.DEFAULT_LENGTH)
        val width = floorToMin(input.widthMm, GranaryBlankRange.MIN_MM, GranaryBlankRange.DEFAULT_WIDTH)
        val angle = floorToMin(input.edgeAngleDeg, GranaryBlankRange.MIN_ANGLE_DEG, GranaryBlankRange.DEFAULT_ANGLE)
        val safe = computeSafe(length, width, angle)
        return GranaryBlankResult(
            kind = GranaryBlankKind.TINY,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = length,
            repairedWidthMm = width,
            repairedAngleDeg = angle,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = true,
            note = "数值极微，已抬到量程下限"
        )
    }

    /** 正常输入：原样落账，safe 三项按同一几何口径成算。 */
    private fun resolveNormal(input: GranaryBlankInput): GranaryBlankResult {
        val safe = computeSafe(input.lengthMm, input.widthMm, input.edgeAngleDeg)
        return GranaryBlankResult(
            kind = GranaryBlankKind.NORMAL,
            originalLengthMm = input.lengthMm,
            originalWidthMm = input.widthMm,
            originalAngleDeg = input.edgeAngleDeg,
            repairedLengthMm = input.lengthMm,
            repairedWidthMm = input.widthMm,
            repairedAngleDeg = input.edgeAngleDeg,
            safeDepthMm = safe.first,
            safeResistance = safe.second,
            safeWear = safe.third,
            repaired = false,
            note = "输入正常"
        )
    }

    /** 极微判定：正值且小于阈值；NaN 与负值不在此列，由上游类别承接。 */
    private fun positiveAndTiny(value: Double): Boolean {
        return isFinite(value) && value > 0.0 && value < GranaryBlankRange.TINY_THRESHOLD
    }

    /** 尺寸夹回 [MIN_MM, MAX_MM]；非有限值回落到默认长度。 */
    private fun clampLength(value: Double): Double {
        if (!isFinite(value)) return GranaryBlankRange.DEFAULT_LENGTH
        return value.coerceIn(GranaryBlankRange.MIN_MM, GranaryBlankRange.MAX_MM)
    }

    /** 刃角夹回 [MIN_ANGLE_DEG, MAX_ANGLE_DEG]；非有限值回落到默认角。 */
    private fun clampAngle(value: Double): Double {
        if (!isFinite(value)) return GranaryBlankRange.DEFAULT_ANGLE
        return value.coerceIn(GranaryBlankRange.MIN_ANGLE_DEG, GranaryBlankRange.MAX_ANGLE_DEG)
    }

    /** 极微抬底：非有限值或非正值回落对应默认值，正值抬到下限。 */
    private fun floorToMin(value: Double, min: Double, fallback: Double): Double {
        if (!isFinite(value) || value <= 0.0) return fallback
        return if (value < min) min else value
    }

    /**
     * 安全成算三元组：深度、阻力、磨损。口径与犁具模块一致，
     * 磨损率夹在 0.01–1.0，保证任何修复取值都不会发散。
     */
    private fun computeSafe(lengthMm: Double, widthMm: Double, angleDeg: Double): Triple<Double, Double, Double> {
        val angleRad = angleDeg * PI / 180.0
        val depthRaw = widthMm * sin(angleRad)
        val depth = if (depthRaw > lengthMm * 0.6) lengthMm * 0.6 else depthRaw
        val resistance = 0.35 + 0.65 * angleDeg / GranaryBlankRange.MAX_ANGLE_DEG
        val edgeThin = 1.0 / (tan(angleRad / 2.0) + 0.15)
        val wear = (0.08 * edgeThin * (lengthMm / widthMm)).coerceIn(0.01, 1.0)
        return Triple(depth, resistance, wear)
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
