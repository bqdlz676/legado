package io.legado.app.core.host.fringeblank

import io.legado.app.core.host.fringeblank.FringeBlankCode.RECOVERED
import io.legado.app.core.host.fringeblank.FringeBlankKind.ALL_NAN
import io.legado.app.core.host.fringeblank.FringeBlankKind.EMPTY_WIDTH
import io.legado.app.core.host.fringeblank.FringeBlankKind.NEGATIVE_HEIGHT
import io.legado.app.core.host.fringeblank.FringeBlankKind.OVERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.UNDERSIZE
import io.legado.app.core.host.fringeblank.FringeBlankKind.ZERO_DENSITY
import io.legado.app.core.host.fringeblank.FringeBlankSeverity.LIGHT
import io.legado.app.core.host.fringeblank.FringeBlankSeverity.SEVERE
import io.legado.app.core.host.fringeblank.FringeBlankSpec.DEFAULT_DENSITY_PER_M
import io.legado.app.core.host.fringeblank.FringeBlankSpec.DEFAULT_HEIGHT_MM
import io.legado.app.core.host.fringeblank.FringeBlankSpec.DEFAULT_WIDTH_M
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MAX_DENSITY_PER_M
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MAX_HEIGHT_MM
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MAX_WIDTH_M
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MIN_DENSITY_PER_M
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MIN_HEIGHT_MM
import io.legado.app.core.host.fringeblank.FringeBlankSpec.MIN_WIDTH_M

/**
 * Host：六种异常输入的兜底处置。
 * 每一类都返回确定结果：数值有限、字段非空、消息明确；
 * 不依赖外部 try/catch，也不向调用方抛异常。
 */
class FringeBlankHost {

    /**
     * 统一入口：按 kindHint 分派到对应兜底口径。
     * 未知类别也走全默认恢复，保证任何入参都有确定对象返回。
     */
    fun resolve(input: FringeBlankInput): FringeBlankResult {
        return when (input.kindHint) {
            EMPTY_WIDTH -> resolveEmptyWidth(input)
            ZERO_DENSITY -> resolveZeroDensity(input)
            NEGATIVE_HEIGHT -> resolveNegativeHeight(input)
            ALL_NAN -> resolveAllNaN(input)
            OVERSIZE -> resolveOversize(input)
            UNDERSIZE -> resolveUndersize(input)
            else -> resolveUnknown(input)
        }
    }

    /** 空机幅：幅宽为零不成立，归一到默认幅宽；绒高与经密取有限值，否则补默认。 */
    private fun resolveEmptyWidth(input: FringeBlankInput): FringeBlankResult {
        val height = finiteOr(input.pileHeightMm, DEFAULT_HEIGHT_MM)
        val density = finiteOr(input.warpDensityPerM, DEFAULT_DENSITY_PER_M)
        val steps = listOf(
            "幅宽零值替换为默认 $DEFAULT_WIDTH_M 米",
            "绒高取有限值 $height 毫米",
            "经密取有限值 $density 根/米"
        )
        return build(
            input = input,
            kind = EMPTY_WIDTH,
            width = DEFAULT_WIDTH_M,
            height = height,
            density = density,
            severity = LIGHT,
            steps = steps,
            message = "空机幅：幅宽为零，已按默认幅宽 $DEFAULT_WIDTH_M 米恢复"
        )
    }

    /** 零经密：织面不成纹，经密归一到默认值；其余字段取有限值。 */
    private fun resolveZeroDensity(input: FringeBlankInput): FringeBlankResult {
        val width = finiteOr(input.widthM, DEFAULT_WIDTH_M)
        val height = finiteOr(input.pileHeightMm, DEFAULT_HEIGHT_MM)
        val steps = listOf(
            "幅宽取有限值 $width 米",
            "绒高取有限值 $height 毫米",
            "经密零值替换为默认 $DEFAULT_DENSITY_PER_M 根/米"
        )
        return build(
            input = input,
            kind = ZERO_DENSITY,
            width = width,
            height = height,
            density = DEFAULT_DENSITY_PER_M,
            severity = LIGHT,
            steps = steps,
            message = "零经密：密度为零，已按默认经密 $DEFAULT_DENSITY_PER_M 根/米恢复"
        )
    }

    /** 负绒高：绒簇方向非法，取绝对值无物理意义，直接归一到默认中绒高度。 */
    private fun resolveNegativeHeight(input: FringeBlankInput): FringeBlankResult {
        val width = finiteOr(input.widthM, DEFAULT_WIDTH_M)
        val density = finiteOr(input.warpDensityPerM, DEFAULT_DENSITY_PER_M)
        val steps = listOf(
            "幅宽取有限值 $width 米",
            "绒高负值替换为默认 $DEFAULT_HEIGHT_MM 毫米",
            "经密取有限值 $density 根/米"
        )
        return build(
            input = input,
            kind = NEGATIVE_HEIGHT,
            width = width,
            height = DEFAULT_HEIGHT_MM,
            density = density,
            severity = SEVERE,
            steps = steps,
            message = "负绒高：原值为负，已按默认绒高 $DEFAULT_HEIGHT_MM 毫米恢复"
        )
    }

    /** 参数全 NaN：三项均非数值，整体回到默认口径，不保留任何 NaN。 */
    private fun resolveAllNaN(input: FringeBlankInput): FringeBlankResult {
        val steps = listOf(
            "幅宽 NaN 替换为默认 $DEFAULT_WIDTH_M 米",
            "绒高 NaN 替换为默认 $DEFAULT_HEIGHT_MM 毫米",
            "经密 NaN 替换为默认 $DEFAULT_DENSITY_PER_M 根/米"
        )
        return build(
            input = input,
            kind = ALL_NAN,
            width = DEFAULT_WIDTH_M,
            height = DEFAULT_HEIGHT_MM,
            density = DEFAULT_DENSITY_PER_M,
            severity = SEVERE,
            steps = steps,
            message = "参数全 NaN：三项均非数值，已全部按默认口径恢复"
        )
    }

    /** 极巨：逐项钳制到上限；原值为 NaN 时回默认值，避免无穷大进入后续计算。 */
    private fun resolveOversize(input: FringeBlankInput): FringeBlankResult {
        val width = clampUpper(input.widthM, MAX_WIDTH_M, DEFAULT_WIDTH_M)
        val height = clampUpper(input.pileHeightMm, MAX_HEIGHT_MM, DEFAULT_HEIGHT_MM)
        val density = clampUpper(input.warpDensityPerM, MAX_DENSITY_PER_M, DEFAULT_DENSITY_PER_M)
        val steps = listOf(
            "幅宽钳制到上限 $MAX_WIDTH_M 米",
            "绒高钳制到上限 $MAX_HEIGHT_MM 毫米",
            "经密钳制到上限 $MAX_DENSITY_PER_M 根/米"
        )
        return build(
            input = input,
            kind = OVERSIZE,
            width = width,
            height = height,
            density = density,
            severity = LIGHT,
            steps = steps,
            message = "极巨：超出上限，已逐项钳制到最大可织口径"
        )
    }

    /** 极微：逐项抬到下限；原值为 NaN 时回默认值，避免零或亚毫米级噪声进入计算。 */
    private fun resolveUndersize(input: FringeBlankInput): FringeBlankResult {
        val width = clampLower(input.widthM, MIN_WIDTH_M, DEFAULT_WIDTH_M)
        val height = clampLower(input.pileHeightMm, MIN_HEIGHT_MM, DEFAULT_HEIGHT_MM)
        val density = clampLower(input.warpDensityPerM, MIN_DENSITY_PER_M, DEFAULT_DENSITY_PER_M)
        val steps = listOf(
            "幅宽抬到下限 $MIN_WIDTH_M 米",
            "绒高抬到下限 $MIN_HEIGHT_MM 毫米",
            "经密抬到下限 $MIN_DENSITY_PER_M 根/米"
        )
        return build(
            input = input,
            kind = UNDERSIZE,
            width = width,
            height = height,
            density = density,
            severity = LIGHT,
            steps = steps,
            message = "极微：低于下限，已逐项抬到最小可织口径"
        )
    }

    /** 未知类别：仍给全默认安全值，message 注明类别号，便于上游补口径。 */
    private fun resolveUnknown(input: FringeBlankInput): FringeBlankResult {
        val steps = listOf(
            "未知类别按全默认口径重建",
            "幅宽 $DEFAULT_WIDTH_M 米",
            "绒高 $DEFAULT_HEIGHT_MM 毫米",
            "经密 $DEFAULT_DENSITY_PER_M 根/米"
        )
        return build(
            input = input,
            kind = input.kindHint,
            width = DEFAULT_WIDTH_M,
            height = DEFAULT_HEIGHT_MM,
            density = DEFAULT_DENSITY_PER_M,
            severity = SEVERE,
            steps = steps,
            message = "未知兜底类别 ${input.kindHint}：已按全默认口径恢复"
        )
    }

    /**
     * 组装兜底结果：原值回写便于审计，处置码固定为已恢复。
     * 归一值与原值分列，调用方可区分“被替换前”与“采用后”的口径。
     */
    private fun build(
        input: FringeBlankInput,
        kind: Int,
        width: Double,
        height: Double,
        density: Double,
        severity: Int,
        steps: List<String>,
        message: String
    ): FringeBlankResult {
        return FringeBlankResult(
            kind = kind,
            normalizedWidthM = width,
            normalizedHeightMm = height,
            normalizedDensityPerM = density,
            originalWidthM = input.widthM,
            originalHeightMm = input.pileHeightMm,
            originalDensityPerM = input.warpDensityPerM,
            severity = severity,
            recoverySteps = steps,
            fallbackCode = RECOVERED,
            message = message
        )
    }

    /** 有限值兜底：NaN 或无穷大时取默认，保证返回值可参与后续四则运算。 */
    private fun finiteOr(value: Double, default: Double): Double {
        return if (value.isFinite()) value else default
    }

    /** 上钳制：NaN 回默认；超过上限取上限；其余保留原值。 */
    private fun clampUpper(value: Double, max: Double, default: Double): Double {
        if (!value.isFinite()) return default
        return if (value > max) max else value
    }

    /** 下钳制：NaN 回默认；低于下限取下限；其余保留原值。 */
    private fun clampLower(value: Double, min: Double, default: Double): Double {
        if (!value.isFinite()) return default
        return if (value < min) min else value
    }
}
