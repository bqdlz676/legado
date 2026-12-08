package io.legado.app.core.host.crucibleform

import kotlin.math.min

/**
 * 熔铸配比计算器（纯 JVM：不读系统钟、不做 IO、不持线程）。
 *
 * 计算口径：
 * 1. 先逐位校验 NaN 与负值，错误码分档返回，派生量回退零值，全程不抛异常；
 * 2. 合法输入下，熔铜量 = 容积 × 装填率 × 铜密度；
 * 3. 炉温峰值 = 熔点 + 风量 × 温升系数，超出封顶温度按封顶取值；
 * 4. 单位锤击变形量 = 基准变形量 × 升温系数 ×（参考砧面 / 实际砧面）。
 *
 * 适用条件：入参为非负有限 Double；常数走 [FormConstants] 注入，默认沿用 [FormConstants.DEFAULT]。
 */
class CrucibleformHost(
    private val constants: FormConstants = FormConstants.DEFAULT
) {

    /** 最近一次回执；初始为零值快照，字段永不为 null，避免上层读状态踩空。 */
    private var lastResult: FormResult = initialResult()

    /** 当前快照只读出口：上层取状态不经过可变中间态。 */
    val state: FormResult
        get() = lastResult

    /**
     * 主入口：传入配比三件套，返回一次确定回执。
     * 为什么重复调用同参得同值：全部计算为纯函数，无随机、无时序、无外部读，幂等可重放。
     */
    fun compute(input: FormInput): FormResult {
        val code = validate(input)
        val result = if (code == FormErrorCode.OK) buildValid(input) else buildInvalid(code)
        lastResult = result
        return result
    }

    /**
     * 入参校验：先拦 NaN 再拦负值，三位依次过闸。
     * 为什么 NaN 先于负值：NaN 与任何数比较都为 false，若先判 `< 0` 会漏网，NaN 一旦进乘法就会把整条派生链染成 NaN。
     */
    private fun validate(input: FormInput): FormErrorCode {
        if (!input.volumeLiters.isFinite()) return FormErrorCode.VOLUME_NAN
        if (input.volumeLiters < 0.0) return FormErrorCode.VOLUME_NEGATIVE
        if (!input.airflow.isFinite()) return FormErrorCode.AIRFLOW_NAN
        if (input.airflow < 0.0) return FormErrorCode.AIRFLOW_NEGATIVE
        if (!input.anvilArea.isFinite()) return FormErrorCode.ANVIL_NAN
        if (input.anvilArea < 0.0) return FormErrorCode.ANVIL_NEGATIVE
        return FormErrorCode.OK
    }

    /** 合法路径：三项派生量依次算出，装填率随回执带回供复核。 */
    private fun buildValid(input: FormInput): FormResult {
        val mass = copperMass(input.volumeLiters)
        val temp = peakTemp(input.airflow)
        val deform = deformation(input.anvilArea, temp)
        return FormResult(
            copperMassKg = mass,
            peakTempC = temp,
            deformationPerBlow = deform,
            fillRate = constants.fillRate,
            errorCode = FormErrorCode.OK,
            message = "熔铸配比成立"
        )
    }

    /** 非法路径：三项派生量统一回退 0.0，错误码与中文说明随回执返回，不抛异常。 */
    private fun buildInvalid(code: FormErrorCode): FormResult = FormResult(
        copperMassKg = 0.0,
        peakTempC = 0.0,
        deformationPerBlow = 0.0,
        fillRate = 0.0,
        errorCode = code,
        message = messageFor(code)
    )

    /**
     * 熔铜量 = 容积 × 装填率 × 铜密度。
     * 为什么乘装填率：坩埚灌满会在升温时溢出，装填率把液面安全余量折进估算；密度取千克每升，量纲直接得千克。
     */
    private fun copperMass(volume: Double): Double =
        volume * constants.fillRate * constants.copperDensityKgPerL

    /**
     * 炉温峰值 = 熔点 + 风量 × 温升系数，再按封顶温度截断。
     * 为什么要封顶：风量与温升在线性段内近似正比，鼓风超过上限后炉膛散热跟不上，继续线性外推会高估温度。
     */
    private fun peakTemp(airflow: Double): Double {
        val raised = constants.meltingPointC + airflow * constants.airflowPerDegree
        return min(raised, constants.tempCapC)
    }

    /**
     * 单位锤击变形量 = 基准变形量 × 升温系数 ×（参考砧面 / 实际砧面）。
     * 为什么与砧面成反比：砧面越大，单次锤击能量分散到单位面积上的份额越小，单位变形量随之减小。
     * 砧面为 0 时反比项无定义，直接回退 0.0，不做除零。
     */
    private fun deformation(anvilArea: Double, peakTemp: Double): Double {
        if (anvilArea <= 0.0) return 0.0
        val heatFactor = heatFactor(peakTemp)
        val areaRatio = constants.anvilRefArea / anvilArea
        return constants.baseDeformation * heatFactor * areaRatio
    }

    /**
     * 升温系数：高出熔点每 200 度加 0.1，封顶加 0.6；熔点以下按 1.0 计。
     * 为什么钳制在 [1.0, 1.6]：温度越高金属越软、变形越易，但软化作⽤有上限，不能让系数无限放大变形量。
     */
    private fun heatFactor(peakTemp: Double): Double {
        val above = (peakTemp - constants.meltingPointC) / 200.0
        val clipped = above.coerceIn(0.0, 0.6)
        return 1.0 + clipped
    }

    /**
     * 温区分档：按峰值温度落入三档之一。
     * 为什么在 Host 内闭包分类：档位只依赖温度常数与熔点，不依赖外部状态，纯函数可重放；
     * 非法回执温度为 0.0，归入 AT_MELT 仅作占位，上层应先看错误码。
     */
    fun tempBand(result: FormResult): FormTempBand = when {
        result.peakTempC < 1120.0 -> FormTempBand.AT_MELT
        result.peakTempC < 1250.0 -> FormTempBand.WARM
        else -> FormTempBand.HOT
    }

    /**
     * 反推：要铸出目标千克铜液，需要多大坩埚容积。
     * 为什么反推口径与正算一致：容积 = 目标质量 /（装填率 × 密度），与 [copperMass] 互为逆运算；
     * 目标质量非正时回退 0.0，不输出负容积。
     */
    fun volumeForMass(targetKg: Double): Double {
        if (!targetKg.isFinite() || targetKg <= 0.0) return 0.0
        val divisor = constants.fillRate * constants.copperDensityKgPerL
        return targetKg / divisor
    }

    /**
     * 反推：要达到目标炉温，至少需要多少风量。
     * 为什么下限托零：目标温低于熔点时鼓风再多也无意义，风量需求回退 0.0；
     * 目标温高于封顶时按封顶反推，避免给出超出炉膛能力的风量指标。
     */
    fun airflowForTemp(targetC: Double): Double {
        if (!targetC.isFinite()) return 0.0
        val cappedTarget = min(targetC, constants.tempCapC)
        if (cappedTarget <= constants.meltingPointC) return 0.0
        return (cappedTarget - constants.meltingPointC) / constants.airflowPerDegree
    }

    /**
     * 是否可进入整型工序：合法回执、变形量为正、炉温达到可锻温区下限。
     * 为什么三条件并列：任一不满足都不该送进整型——非法回执结论不可用，零变形打了也白打，
     * 温度不够金属脆，重击易裂。
     */
    fun isWorkable(result: FormResult): Boolean {
        if (result.errorCode != FormErrorCode.OK) return false
        if (result.deformationPerBlow <= 0.0) return false
        return result.peakTempC >= 1120.0
    }

    /** 错误码到中文提示的映射：文案只做展示，判定仍以枚举码为准。 */
    private fun messageFor(code: FormErrorCode): String = when (code) {
        FormErrorCode.OK -> "熔铸配比成立"
        FormErrorCode.VOLUME_NAN -> "坩埚容积不是数字，派生量按零值回退"
        FormErrorCode.VOLUME_NEGATIVE -> "坩埚容积为负，非法输入，派生量按零值回退"
        FormErrorCode.AIRFLOW_NAN -> "风箱风量不是数字，派生量按零值回退"
        FormErrorCode.AIRFLOW_NEGATIVE -> "风箱风量为负，非法输入，派生量按零值回退"
        FormErrorCode.ANVIL_NAN -> "砧面尺寸不是数字，派生量按零值回退"
        FormErrorCode.ANVIL_NEGATIVE -> "砧面尺寸为负，非法输入，派生量按零值回退"
    }

    /** 初始零值快照：尚未计算时三项派生量为 0.0，消息标明未计算状态。 */
    private fun initialResult(): FormResult = FormResult(
        copperMassKg = 0.0,
        peakTempC = 0.0,
        deformationPerBlow = 0.0,
        fillRate = 0.0,
        errorCode = FormErrorCode.OK,
        message = "尚未计算"
    )
}
