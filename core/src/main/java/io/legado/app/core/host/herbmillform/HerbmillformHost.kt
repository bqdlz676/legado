package io.legado.app.core.host.herbmillform

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * 碾槽形制核算入口。
 * 职责：校验几何参数 → 估算单次投料量 → 估算碾磨接触面积 → 折算出粉率，
 * 并在此基础上给出批次产量、行程碾次、小时产能与投料档位等派生注记。
 * 约定：任何越界、NaN、除零风险都在本层兜住，向外只回结果对象，不抛异常。
 */
class HerbmillformHost {

    /** 主算方法：入参非法时返回对应错误码与安全默认值；success=false 时数值不参与汇总。
     * 非法口径在本层统一兜住，避免错误形制继续产出投料量与产能注记写进台账。 */
    fun calculate(input: HerbmillformInput): HerbmillformResult {
        val length = input.lengthCm
        val width = input.mouthWidthCm
        val diameter = input.rollerDiameterCm

        // 先逐项校验：任一参数非法即提前返回，避免在非法值上继续做几何推算。
        val lengthCode = checkLength(length)
        if (lengthCode != HerbmillformErrorCode.OK) {
            return fail(lengthCode, "槽长 ${formatValue(length)} 不在工艺区间")
        }
        val widthCode = checkWidth(width)
        if (widthCode != HerbmillformErrorCode.OK) {
            return fail(widthCode, "槽口宽 ${formatValue(width)} 不在工艺区间")
        }
        val diameterCode = checkDiameter(diameter)
        if (diameterCode != HerbmillformErrorCode.OK) {
            return fail(diameterCode, "碾轮径 ${formatValue(diameter)} 不在工艺区间")
        }
        // 几何硬约束：碾轮径必须小于槽长，否则轮子在槽内无法整周回转，形制不成立。
        if (diameter > length) {
            return fail(HerbmillformErrorCode.RATIO_INVALID, "碾轮径大于槽长，轮体无法在槽内回转")
        }

        val usableLength = length * HerbmillformLimits.LENGTH_USABLE_RATIO
        val usableWidth = width * HerbmillformLimits.WIDTH_USABLE_RATIO
        val rollerWidth = width * HerbmillformLimits.ROLLER_WIDTH_RATIO
        val volumeCm3 = usableLength * usableWidth * HerbmillformLimits.FEED_THICKNESS_CM
        val feedKg = volumeCm3 * HerbmillformLimits.BULK_DENSITY_G_PER_CM3 / 1000.0
        val grindArea = PI * diameter * rollerWidth
        val yieldRate = computeYieldRate(length, diameter)
        return HerbmillformResult(
            success = true,
            errorCode = HerbmillformErrorCode.OK,
            feedKg = feedKg,
            grindAreaCm2 = grindArea,
            yieldRate = yieldRate,
            usableLengthCm = usableLength,
            usableWidthCm = usableWidth,
            rollerWidthCm = rollerWidth,
            volumeCm3 = volumeCm3,
            message = "形制核算完成"
        )
    }

    /**
     * 批次估算产量（kg）：单槽投料 × 碾制轮次 × 出粉率。
     * 适用条件：批次内每槽形制一致、材质堆积密度不变；cycles 非正按 0 轮处理。
     * 输入形制非法时回 0，不把错误形制的估算量写进台账。
     */
    fun estimateBatchOutput(input: HerbmillformInput, cycles: Int): Double {
        val result = calculate(input)
        if (!result.success || cycles <= 0) return 0.0
        return result.feedKg * cycles * result.yieldRate
    }

    /**
     * 单次推碾行程内碾轮滚过的碾次：槽长 / 轮径。
     * 轮径已由主流程校验为正，此处再做一次除零保护；结果向下取整用于注记，不做四舍五入。
     */
    fun passesPerStroke(lengthCm: Double, rollerDiameterCm: Double): Int {
        // 非有限值（NaN/±Inf）按无计：Inf 不能饱和成 Int.MAX 当碾次返回。
        if (!rollerDiameterCm.isFinite() || rollerDiameterCm <= 0.0) return 0
        if (!lengthCm.isFinite() || lengthCm <= 0.0) return 0
        return (lengthCm / rollerDiameterCm).toInt()
    }

    /**
     * 小时产能（kg/h）：单槽投料 × 每小时轮次 × 出粉率。
     * 工时低于下限视为记录异常，回 0 避免把过快的工时折算成虚高产能够；cycleMinutes 非正同样回 0。
     */
    fun hourlyCapacity(input: HerbmillformInput, cycleMinutes: Double): Double {
        val result = calculate(input)
        if (!result.success) return 0.0
        if (cycleMinutes.isNaN() || cycleMinutes < HerbmillformLimits.MIN_CYCLE_MINUTES) return 0.0
        val cyclesPerHour = 60.0 / cycleMinutes
        return result.feedKg * cyclesPerHour * result.yieldRate
    }

    /** 投料档位：按单槽投料公斤数分 LOW/MEDIUM/HIGH，分界值见 Limits 注释。 */
    fun assessFeedLevel(feedKg: Double): FeedLevel {
        if (feedKg < HerbmillformLimits.LOW_FEED_KG) return FeedLevel.LOW
        if (feedKg > HerbmillformLimits.HIGH_FEED_KG) return FeedLevel.HIGH
        return FeedLevel.MEDIUM
    }

    /**
     * 入参问题清单：把逐项校验结果翻成可读条目，供录入口提示复核。
     * 返回空列表表示形制可用；清单按槽长、槽口宽、轮径、轮槽比的顺序排列。
     */
    fun validateIssues(input: HerbmillformInput): List<String> {
        val issues = mutableListOf<String>()
        if (checkLength(input.lengthCm) != HerbmillformErrorCode.OK) {
            issues.add("槽长 ${formatValue(input.lengthCm)} 非正、NaN 或超出工艺区间")
        }
        if (checkWidth(input.mouthWidthCm) != HerbmillformErrorCode.OK) {
            issues.add("槽口宽 ${formatValue(input.mouthWidthCm)} 非正、NaN 或超出工艺区间")
        }
        if (checkDiameter(input.rollerDiameterCm) != HerbmillformErrorCode.OK) {
            issues.add("碾轮径 ${formatValue(input.rollerDiameterCm)} 非正、NaN 或超出工艺区间")
        }
        if (issues.isEmpty() && input.rollerDiameterCm > input.lengthCm) {
            issues.add("碾轮径大于槽长，轮体无法在槽内回转")
        }
        return issues
    }

    /** 槽长校验：NaN、非正、超上下限均判非法；区间取值见 Limits 注释。 */
    private fun checkLength(length: Double): HerbmillformErrorCode {
        if (length.isNaN() || length <= HerbmillformLimits.MIN_LENGTH_CM ||
            length > HerbmillformLimits.MAX_LENGTH_CM
        ) {
            return HerbmillformErrorCode.LENGTH_INVALID
        }
        return HerbmillformErrorCode.OK
    }

    /** 槽口宽校验：同槽长口径；零宽槽无法盛料，单列 WIDTH_INVALID。 */
    private fun checkWidth(width: Double): HerbmillformErrorCode {
        if (width.isNaN() || width <= HerbmillformLimits.MIN_WIDTH_CM ||
            width > HerbmillformLimits.MAX_WIDTH_CM
        ) {
            return HerbmillformErrorCode.WIDTH_INVALID
        }
        return HerbmillformErrorCode.OK
    }

    /** 碾轮径校验：轮径过小碾压强不足，过大则与槽长冲突，分别在本层与 RATIO 层拦截。 */
    private fun checkDiameter(diameter: Double): HerbmillformErrorCode {
        if (diameter.isNaN() || diameter <= HerbmillformLimits.MIN_DIAMETER_CM ||
            diameter > HerbmillformLimits.MAX_DIAMETER_CM
        ) {
            return HerbmillformErrorCode.DIAMETER_INVALID
        }
        return HerbmillformErrorCode.OK
    }

    /**
     * 出粉率：以轮槽比（轮径/槽长）为修正项。轮径相对槽长越大，单次行程碾压次数越足，出粉率越高。
     * length 已通过校验必为正，除法安全；结果钳制在 [YIELD_MIN, YIELD_MAX]，
     * 避免极端形制给出超界比率。
     */
    private fun computeYieldRate(length: Double, diameter: Double): Double {
        val ratio = diameter / length
        val raw = HerbmillformLimits.YIELD_BASE + HerbmillformLimits.YIELD_RATIO_COEF * ratio
        return min(HerbmillformLimits.YIELD_MAX, max(HerbmillformLimits.YIELD_MIN, raw))
    }

    /** 统一失败出口：数值字段回落为 0，message 带错误码与原因，供上层注记留痕。 */
    private fun fail(code: HerbmillformErrorCode, message: String): HerbmillformResult {
        return HerbmillformResult(
            success = false,
            errorCode = code,
            feedKg = 0.0,
            grindAreaCm2 = 0.0,
            yieldRate = 0.0,
            usableLengthCm = 0.0,
            usableWidthCm = 0.0,
            rollerWidthCm = 0.0,
            volumeCm3 = 0.0,
            message = message
        )
    }

    /** 错误值格式化：NaN 直接标注，避免把 NaN 写进注记文本。 */
    private fun formatValue(value: Double): String {
        return if (value.isNaN()) "NaN" else value.toString()
    }
}
