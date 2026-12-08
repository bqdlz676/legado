package io.legado.app.core.host.countingrodform

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 形制推算主机：纯函数编排，先校验后计算；越界返回错误码对象而不是抛异常。
 * 适用条件：筹长、筹径为毫米量级正数，位数为正整数；非有限值在入口先拦截。
 */
class CountingrodformHost {

    /** 九数均筹：1–9 用筹数求和 29，除以 9 得每位期望用筹量，用于估整批方案筹束规模。 */
    fun expectedRodsPerDigit(): Double = DIGIT_ROD_COUNT.values.sum().toDouble() / 9.0

    /** 单字用筹：只认 1–9；越界字位返回 0，由上层在入参校验阶段拦截。 */
    fun rodsForDigit(digit: Int): Int = DIGIT_ROD_COUNT[digit] ?: 0

    /** 整批用筹估计：位数 × 每位期望筹数，向上取整——宁多备筹，不使中途缺筹。 */
    fun estimateRodCount(digits: Int): Int {
        if (digits <= 0) return 0
        val raw = digits * expectedRodsPerDigit()
        return ceil(raw).toInt()
    }

    /** 满筹上界：每位最多五筹，给出最坏备筹量，供束径与成本对照。 */
    fun maxRodCount(digits: Int): Int =
        if (digits <= 0) 0 else digits * FormLimits.MAX_RODS_PER_DIGIT

    /** 稀筹下界：每位最少一筹，给出最省筹情形，供双权重方案对照。 */
    fun minRodCount(digits: Int): Int =
        if (digits <= 0) 0 else digits * FormLimits.MIN_RODS_PER_DIGIT

    /** 给定数字序列逐位累加用筹：序列为空记零；越界字位按零筹处理。 */
    fun rodsForSequence(digits: List<Int>): Int =
        digits.sumOf { rodsForDigit(it) }

    /** 每位占位宽度：筹径乘交错间隙比；筹径非正回零，避免乘出负占位。 */
    fun slotWidthMm(diameterMm: Double): Double =
        if (diameterMm <= 0.0) 0.0 else diameterMm * FormLimits.SLOT_DIAMETER_RATIO

    /**
     * 筹束直径：N 根圆筹并成一束，按截面积等圆折算——
     * 单筹面积 π(d/2)²，N 根总面积 N·π(d/2)²，束直径 d·√N。
     * 适用条件：d>0、rods>0；任一为零先拦截，保证绝不除零。
     */
    fun bundleDiameterMm(diameterMm: Double, rods: Int): Double {
        if (diameterMm <= 0.0 || rods <= 0) return 0.0
        return diameterMm * sqrt(rods.toDouble())
    }

    /** 束截面积：等圆折算束径对应的圆面积；束径非正回零，避免负面积。 */
    fun bundleAreaMm2(bundleDiameterMm: Double): Double {
        if (bundleDiameterMm <= 0.0) return 0.0
        val radius = bundleDiameterMm / 2.0
        return PI * radius * radius
    }

    /** 密铺束径：按填充系数反推——束面积等于单筹总面积除以填充系数，再等圆折算。 */
    fun packedBundleDiameterMm(diameterMm: Double, rods: Int): Double {
        if (diameterMm <= 0.0 || rods <= 0) return 0.0
        val singleArea = PI * (diameterMm / 2.0) * (diameterMm / 2.0)
        val packedArea = rods * singleArea / FormLimits.PACKING_FACTOR
        val radius = sqrt(packedArea / PI)
        return 2.0 * radius
    }

    /** 束周长：束径对应的圆周长；束径非正回零，供束绳长度估算。 */
    fun bundlePerimeterMm(bundleDiameterMm: Double): Double =
        if (bundleDiameterMm <= 0.0) 0.0 else PI * bundleDiameterMm

    /**
     * 位数上界：筹长除以每字占位（筹径 × 1.2），向下取整，再封顶到 MAX_DIGITS。
     * 适用条件：筹长、筹径均为正；筹径为零先拦截，避免除零得到无穷位。
     */
    fun digitUpperBound(lengthMm: Double, diameterMm: Double): Int {
        if (lengthMm <= 0.0 || diameterMm <= 0.0) return 0
        val slot = diameterMm * FormLimits.SLOT_DIAMETER_RATIO
        val bound = floor(lengthMm / slot).toInt()
        return bound.coerceIn(FormLimits.MIN_DIGITS, FormLimits.MAX_DIGITS)
    }

    /**
     * 筹面覆盖率：实际摆位数与板面上界位数之比，反映筹板空间松紧。
     * 分母为上界，上界为零时返回 0，避免除零。
     */
    fun coverageRatio(digits: Int, upperBound: Int): Double {
        if (upperBound <= 0) return 0.0
        return digits.toDouble() / upperBound.toDouble()
    }

    /** 束积派生：用筹估计、等圆束径与束面积一并给出，供备料排程直接取用。 */
    fun estimateBundle(diameterMm: Double, digits: Int): BundleEstimate {
        val rods = estimateRodCount(digits)
        val diameter = bundleDiameterMm(diameterMm, rods)
        return BundleEstimate(
            rods = rods,
            bundleDiameterMm = diameter,
            areaMm2 = bundleAreaMm2(diameter)
        )
    }

    /** 长度越界折算：把超长 / 超短长度夹到合法档，供兜底视图展示。 */
    fun clampLength(lengthMm: Double): Double =
        lengthMm.coerceIn(FormLimits.MIN_LENGTH_MM, FormLimits.MAX_LENGTH_MM)

    /** 筹径越界折算：把零径 / 巨径夹到合法档，供兜底视图展示。 */
    fun clampDiameter(diameterMm: Double): Double =
        diameterMm.coerceIn(FormLimits.MIN_DIAMETER_MM, FormLimits.MAX_DIAMETER_MM)

    /** 入参预警：分字段列出越界项，全部合法返回空清单；不抛异常。 */
    fun warnings(input: FormInput): List<String> {
        val out = mutableListOf<String>()
        if (!input.lengthMm.isFinite()) out.add("筹长非有限")
        if (!input.diameterMm.isFinite()) out.add("筹径非有限")
        if (input.lengthMm < FormLimits.MIN_LENGTH_MM ||
            input.lengthMm > FormLimits.MAX_LENGTH_MM
        ) out.add("筹长越界")
        if (input.diameterMm < FormLimits.MIN_DIAMETER_MM ||
            input.diameterMm > FormLimits.MAX_DIAMETER_MM
        ) out.add("筹径越界")
        if (input.digits < FormLimits.MIN_DIGITS ||
            input.digits > FormLimits.MAX_DIGITS
        ) out.add("位数越界")
        return out
    }

    /**
     * 主入口：先查有限性，再分字段越界，全部通过才进入推算。
     * 为什么校验顺序与兜底零值收口在这一个入口：有限性先于区间比较、越界字段不进公式，
     * 外部不另拼束径/覆盖率推算，避免各调用方对位数与筹径边界各写一套判定。
     */
    fun evaluate(input: FormInput): FormResult {
        if (!input.lengthMm.isFinite() || !input.diameterMm.isFinite()) {
            return fail(FormCode.NON_FINITE, "长度或筹径含 NaN / 无穷，不参与推算")
        }
        if (input.lengthMm < FormLimits.MIN_LENGTH_MM ||
            input.lengthMm > FormLimits.MAX_LENGTH_MM
        ) {
            return fail(FormCode.BAD_LENGTH, "筹长越界：须在 10.0–300.0 毫米")
        }
        if (input.diameterMm < FormLimits.MIN_DIAMETER_MM ||
            input.diameterMm > FormLimits.MAX_DIAMETER_MM
        ) {
            return fail(FormCode.BAD_DIAMETER, "筹径越界：须在 0.1–10.0 毫米")
        }
        if (input.digits < FormLimits.MIN_DIGITS ||
            input.digits > FormLimits.MAX_DIGITS
        ) {
            return fail(FormCode.BAD_DIGITS, "位数越界：须在 1–36 之间")
        }
        val rods = estimateRodCount(input.digits)
        val minRods = minRodCount(input.digits)
        val maxRods = maxRodCount(input.digits)
        val bundle = bundleDiameterMm(input.diameterMm, rods)
        val area = bundleAreaMm2(bundle)
        val bound = digitUpperBound(input.lengthMm, input.diameterMm)
        val coverage = coverageRatio(input.digits, bound)
        return FormResult(
            ok = true,
            code = FormCode.OK,
            message = "形制推算完成",
            rodCount = rods,
            minRodCount = minRods,
            maxRodCount = maxRods,
            bundleDiameterMm = bundle,
            bundleAreaMm2 = area,
            digitUpperBound = bound,
            coverageRatio = coverage
        )
    }

    /** 越界兜底：所有数值字段给零值确定对象，调用方可凭 ok/code 分流。 */
    private fun fail(code: Int, message: String): FormResult = FormResult(
        ok = false,
        code = code,
        message = message,
        rodCount = 0,
        minRodCount = 0,
        maxRodCount = 0,
        bundleDiameterMm = 0.0,
        bundleAreaMm2 = 0.0,
        digitUpperBound = 0,
        coverageRatio = 0.0
    )
}
