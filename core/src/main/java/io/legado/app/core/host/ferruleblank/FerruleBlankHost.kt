package io.legado.app.core.host.ferruleblank

/**
 * 六种兜底 Host：每种案例一个显式处理器，外加 dispatch 按固定优先级分流。
 * 分流优先级写死：空对象 → 全 NaN → 零杖径 → 负杖长 → 极巨 → 极微 → 正常；
 * 先判空与 NaN 再做数值比较，避免 NaN 比较导致分支落空。
 */
object FerruleBlankHost {

    /** 空杖身：三项全缺，整体回落默认杖，下游按兜底件标注。 */
    fun handleEmptyStaff(): FerruleBlankResult = FerruleBlankResult(
        caseCode = FerruleBlankCodes.CASE_EMPTY,
        caseName = "空杖身",
        recoveredLengthM = FerruleBlankLimits.FALLBACK_LENGTH_M,
        recoveredDiameterM = FerruleBlankLimits.FALLBACK_DIAMETER_M,
        recoveredModulusGpa = FerruleBlankLimits.FALLBACK_MODULUS_GPA,
        fallback = true,
        policyNote = policy(FerruleBlankCodes.CASE_EMPTY),
        completeness = 0.0,
        message = "杖身参数全缺，已按默认杖回落，需补测后再出正式注记。"
    )

    /** 零杖径：截面不存在，杖径回落默认值；其余项若非有限值一并回落。 */
    fun handleZeroDiameter(lengthM: Double?, modulusGpa: Double?): FerruleBlankResult =
        FerruleBlankResult(
            caseCode = FerruleBlankCodes.CASE_ZERO_DIAMETER,
            caseName = "零杖径",
            recoveredLengthM = finiteOrFallback(lengthM, FerruleBlankLimits.FALLBACK_LENGTH_M),
            recoveredDiameterM = FerruleBlankLimits.FALLBACK_DIAMETER_M,
            recoveredModulusGpa = finiteOrFallback(modulusGpa, FerruleBlankLimits.FALLBACK_MODULUS_GPA),
            fallback = true,
            policyNote = policy(FerruleBlankCodes.CASE_ZERO_DIAMETER),
            completeness = completeness(lengthM, null, modulusGpa),
            message = "杖径为零，截面惯性矩无意义，杖径已回落默认值。"
        )

    /** 负杖长：长度方向不成立，长度回落默认值；其余项按有限值保留。 */
    fun handleNegativeLength(diameterM: Double?, modulusGpa: Double?): FerruleBlankResult =
        FerruleBlankResult(
            caseCode = FerruleBlankCodes.CASE_NEGATIVE_LENGTH,
            caseName = "负杖长",
            recoveredLengthM = FerruleBlankLimits.FALLBACK_LENGTH_M,
            recoveredDiameterM = finiteOrFallback(diameterM, FerruleBlankLimits.FALLBACK_DIAMETER_M),
            recoveredModulusGpa = finiteOrFallback(modulusGpa, FerruleBlankLimits.FALLBACK_MODULUS_GPA),
            fallback = true,
            policyNote = policy(FerruleBlankCodes.CASE_NEGATIVE_LENGTH),
            completeness = completeness(null, diameterM, modulusGpa),
            message = "杖长为负，量具读数或符号有误，长度已回落默认值。"
        )

    /** 参数全 NaN：三项非空但全是非数字，整体回落默认杖。 */
    fun handleAllNaN(): FerruleBlankResult = FerruleBlankResult(
        caseCode = FerruleBlankCodes.CASE_ALL_NAN,
        caseName = "参数全 NaN",
        recoveredLengthM = FerruleBlankLimits.FALLBACK_LENGTH_M,
        recoveredDiameterM = FerruleBlankLimits.FALLBACK_DIAMETER_M,
        recoveredModulusGpa = FerruleBlankLimits.FALLBACK_MODULUS_GPA,
        fallback = true,
        policyNote = policy(FerruleBlankCodes.CASE_ALL_NAN),
        completeness = 0.0,
        message = "三项参数均为 NaN，数据未解析成功，已按默认杖回落。"
    )

    /** 极巨：任一参数超上限，超上限项钳到上限；缺失/非有限项回落默认值。 */
    fun handleExtremeLarge(
        lengthM: Double?,
        diameterM: Double?,
        modulusGpa: Double?
    ): FerruleBlankResult = FerruleBlankResult(
        caseCode = FerruleBlankCodes.CASE_EXTREME_LARGE,
        caseName = "极巨",
        recoveredLengthM = clampOrFallback(lengthM, FerruleBlankLimits.MIN_LENGTH_M, FerruleBlankLimits.MAX_LENGTH_M),
        recoveredDiameterM = clampOrFallback(diameterM, FerruleBlankLimits.MIN_DIAMETER_M, FerruleBlankLimits.MAX_DIAMETER_M),
        recoveredModulusGpa = clampOrFallback(modulusGpa, FerruleBlankLimits.MIN_MODULUS_GPA, FerruleBlankLimits.MAX_MODULUS_GPA),
        fallback = true,
        policyNote = policy(FerruleBlankCodes.CASE_EXTREME_LARGE),
        completeness = completeness(lengthM, diameterM, modulusGpa),
        message = "参数超出上限，已钳到限值内，原值疑似单位填错需复核。"
    )

    /** 极微：任一参数低于下限，低于下限项钳到下限；缺失/非有限项回落默认值。 */
    fun handleExtremeSmall(
        lengthM: Double?,
        diameterM: Double?,
        modulusGpa: Double?
    ): FerruleBlankResult = FerruleBlankResult(
        caseCode = FerruleBlankCodes.CASE_EXTREME_SMALL,
        caseName = "极微",
        recoveredLengthM = clampOrFallback(lengthM, FerruleBlankLimits.MIN_LENGTH_M, FerruleBlankLimits.MAX_LENGTH_M),
        recoveredDiameterM = clampOrFallback(diameterM, FerruleBlankLimits.MIN_DIAMETER_M, FerruleBlankLimits.MAX_DIAMETER_M),
        recoveredModulusGpa = clampOrFallback(modulusGpa, FerruleBlankLimits.MIN_MODULUS_GPA, FerruleBlankLimits.MAX_MODULUS_GPA),
        fallback = true,
        policyNote = policy(FerruleBlankCodes.CASE_EXTREME_SMALL),
        completeness = completeness(lengthM, diameterM, modulusGpa),
        message = "参数低于下限，已钳到限值内，原值疑似漏记小数需复核。"
    )

    /** 分流主入口：按固定优先级匹配案例；正常输入原样保留并标 fallback=false。 */
    fun dispatch(input: FerruleBlankInput): FerruleBlankResult {
        val len = input.lengthM
        val dia = input.diameterM
        val mod = input.modulusGpa
        if (len == null && dia == null && mod == null) return handleEmptyStaff()
        if (allNaN(len, dia, mod)) return handleAllNaN()
        if (dia != null && dia == 0.0) return handleZeroDiameter(len, mod)
        if (len != null && len < 0.0) return handleNegativeLength(dia, mod)
        if (anyAboveMax(len, dia, mod)) return handleExtremeLarge(len, dia, mod)
        if (anyBelowMin(len, dia, mod)) return handleExtremeSmall(len, dia, mod)
        return FerruleBlankResult(
            caseCode = FerruleBlankCodes.CASE_OK,
            caseName = "正常",
            recoveredLengthM = len ?: FerruleBlankLimits.FALLBACK_LENGTH_M,
            recoveredDiameterM = dia ?: FerruleBlankLimits.FALLBACK_DIAMETER_M,
            recoveredModulusGpa = mod ?: FerruleBlankLimits.FALLBACK_MODULUS_GPA,
            fallback = false,
            policyNote = policy(FerruleBlankCodes.CASE_OK),
            completeness = completeness(len, dia, mod),
            message = "参数在限值区间内，原样保留。"
        )
    }

    /** 默认兜底杖：上游完全缺参时的公共回落对象，与空杖身处理器同源，避免两处默认值漂移。 */
    fun defaultStaff(): FerruleBlankResult = handleEmptyStaff()

    /** 恢复值区间校验：对外暴露，供统计层与测试共用同一口径；任一项越界即判无效。 */
    fun isRecoveredValid(r: FerruleBlankResult): Boolean {
        val lenOk = r.recoveredLengthM >= FerruleBlankLimits.MIN_LENGTH_M &&
            r.recoveredLengthM <= FerruleBlankLimits.MAX_LENGTH_M
        val diaOk = r.recoveredDiameterM >= FerruleBlankLimits.MIN_DIAMETER_M &&
            r.recoveredDiameterM <= FerruleBlankLimits.MAX_DIAMETER_M
        val modOk = r.recoveredModulusGpa >= FerruleBlankLimits.MIN_MODULUS_GPA &&
            r.recoveredModulusGpa <= FerruleBlankLimits.MAX_MODULUS_GPA
        return lenOk && diaOk && modOk
    }

    // —— 内部辅助：有限性判断与钳制，全部对 null/NaN 设防，不抛异常。 ——

    private fun policy(code: String): String = FerruleBlankPolicies.policyFor(code)

    private fun finite(v: Double?): Boolean = v != null && !v.isNaN() && !v.isInfinite()

    /** 完整度：三项中有限值占比，0..1；用于衡量上游数据缺失程度，不参与兜底取值。 */
    private fun completeness(len: Double?, dia: Double?, mod: Double?): Double {
        var count = 0
        if (finite(len)) count += 1
        if (finite(dia)) count += 1
        if (finite(mod)) count += 1
        return count / 3.0
    }

    private fun finiteOrFallback(v: Double?, fallback: Double): Double {
        if (!finite(v)) return fallback
        val x = v ?: return fallback
        return x
    }

    private fun allNaN(len: Double?, dia: Double?, mod: Double?): Boolean {
        val list = listOf(len, dia, mod)
        return list.all { it != null && it.isNaN() }
    }

    private fun anyAboveMax(len: Double?, dia: Double?, mod: Double?): Boolean {
        val l = len.takeIf { finite(it) }
        val d = dia.takeIf { finite(it) }
        val m = mod.takeIf { finite(it) }
        return (l != null && l > FerruleBlankLimits.MAX_LENGTH_M) ||
            (d != null && d > FerruleBlankLimits.MAX_DIAMETER_M) ||
            (m != null && m > FerruleBlankLimits.MAX_MODULUS_GPA)
    }

    private fun anyBelowMin(len: Double?, dia: Double?, mod: Double?): Boolean {
        val l = len.takeIf { finite(it) }
        val d = dia.takeIf { finite(it) }
        val m = mod.takeIf { finite(it) }
        return (l != null && l < FerruleBlankLimits.MIN_LENGTH_M) ||
            (d != null && d < FerruleBlankLimits.MIN_DIAMETER_M) ||
            (m != null && m < FerruleBlankLimits.MIN_MODULUS_GPA)
    }

    private fun clampOrFallback(v: Double?, min: Double, max: Double): Double {
        if (!finite(v)) return fallbackForRange(min, max)
        val x = v ?: return fallbackForRange(min, max)
        return when {
            x > max -> max
            x < min -> min
            else -> x
        }
    }

    /** 钳制场景下缺值回落区间中值，保证恢复值一定落在 [min, max] 内。 */
    private fun fallbackForRange(min: Double, max: Double): Double = (min + max) / 2.0
}
