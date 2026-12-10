package io.legado.app.core.host.ricehullerform

import kotlin.math.PI
import kotlin.math.max

/**
 * 砻盘形制宿主：只做参数校验与三项折算，不读写外部状态、不计时、不取随机数。
 * 为什么错误走码不走异常：边界（0、负值、NaN、极大极小）在生产上必然出现，抛异常会断料流；
 * 统一返回错误码与零值结果，上层可直接落兜底展示。
 *
 * 收口取舍：三项入参按闭区间校验、端点等号原样接受，贴边只降 Degraded 不拒收，是为了把「选型偏紧」与「非法输入」分开；折算全部走有限浮点并钳到非负，除零退零值带防除零码，不除零爆 inf；评级阈值只作选型参考、不改出参，面板据此提示而不是替用户改参数。
 */
class RicehullerFormHost {

    // 累计评估次数与最近一次结果，供统计件快照；初始即为确定零值，全程不持 null。
    private var evaluatedCount: Int = 0
    private var failedCount: Int = 0
    private var totalCapacity: Double = 0.0
    private var maxCapacity: Double = 0.0
    private var lastOutcome: RicehullerFormOutcome = zeroOutcome()
    private var lastMargin: RicehullerFormMargin = zeroMargin()
    private var lastReport: RicehullerFormFieldReport = zeroReport()

    /** 入口：评估一组形制参数，返回四态之一；任何非法入参都收敛到 Failed，不向外抛异常。 */
    fun evaluate(spec: RicehullerFormSpec): RicehullerFormState {
        val err = validate(spec)
        val report = buildReport(spec)
        if (err != RicehullerFormErr.OK) {
            evaluatedCount += 1
            failedCount += 1
            lastOutcome = RicehullerFormOutcome(err.code, err.label, 0.0, 0.0, 0.0, 0.0, 0.0, "")
            lastMargin = zeroMargin()
            lastReport = report
            return RicehullerFormState.Failed(err.code, err.label)
        }
        val outcome = compute(spec)
        val margin = computeMargin(spec)
        evaluatedCount += 1
        totalCapacity += outcome.capacityIndex
        maxCapacity = max(maxCapacity, outcome.capacityIndex)
        lastOutcome = outcome
        lastMargin = margin
        lastReport = report
        return if (isNearEdge(margin)) {
            RicehullerFormState.Degraded(outcome)
        } else {
            RicehullerFormState.Ready(outcome)
        }
    }

    /** 校验顺序：先查 NaN（NaN 参与大小比较恒为 false，必须先拦），再逐项查越界。 */
    private fun validate(spec: RicehullerFormSpec): RicehullerFormErr {
        if (spec.diameterMm.isNaN() || spec.layerThicknessMm.isNaN() || spec.rotationRpm.isNaN()) {
            return RicehullerFormErr.ERR_NAN
        }
        if (spec.diameterMm < FORM_DIAMETER_MIN_MM || spec.diameterMm > FORM_DIAMETER_MAX_MM) {
            return RicehullerFormErr.ERR_DIAMETER
        }
        if (spec.layerThicknessMm < FORM_LAYER_MIN_MM || spec.layerThicknessMm > FORM_LAYER_MAX_MM) {
            return RicehullerFormErr.ERR_LAYER
        }
        if (spec.rotationRpm < FORM_RPM_MIN || spec.rotationRpm > FORM_RPM_MAX) {
            return RicehullerFormErr.ERR_RPM
        }
        return RicehullerFormErr.OK
    }

    /** 三项折算：脱壳能力看盘面×线速÷料层；处理量看料层体积×容重；动力看扭矩×角速度。 */
    private fun compute(spec: RicehullerFormSpec): RicehullerFormOutcome {
        val radiusMm = spec.diameterMm / 2.0
        val radiusM = radiusMm / 1000.0
        if (radiusM <= 0.0 || spec.layerThicknessMm <= 0.0) {
            // 防除零：半径或料层为非正时直接退零值并挂防除零码，不做除法。
            return RicehullerFormOutcome(
                RicehullerFormErr.ERR_ZERO_DIV.code,
                RicehullerFormErr.ERR_ZERO_DIV.label,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                RicehullerFormGrade.LOOSE.label
            )
        }
        val areaMm2 = PI * radiusMm * radiusMm
        val areaM2 = areaMm2 / 1_000_000.0
        val rimSpeedMps = PI * (spec.diameterMm / 1000.0) * spec.rotationRpm / 60.0

        // 脱壳能力指数：盘面越大、线速越快、料层越薄，单位时间脱壳接触越充分。
        val capacityIndex = areaM2 * rimSpeedMps / spec.layerThicknessMm

        // 单次处理量：盘上料层体积（立方厘米）× 容重 × 填充系数，再折算成千克。
        val volumeCm3 = areaMm2 * spec.layerThicknessMm / 1000.0
        val batchKg = volumeCm3 * GRAIN_BULK_DENSITY_G_PER_CM3 * FILL_FACTOR / 1000.0

        // 需动力：持料质量产生的扭矩乘角速度，除以传动效率再乘功率裕量。
        val torqueNm = batchKg * radiusM * 9.81
        val omegaRadPerSec = spec.rotationRpm * 2.0 * PI / 60.0
        val powerKw = torqueNm * omegaRadPerSec / 1000.0 / DRIVE_EFFICIENCY * POWER_MARGIN

        return RicehullerFormOutcome(
            errCode = RicehullerFormErr.OK.code,
            errLabel = RicehullerFormErr.OK.label,
            capacityIndex = capacityIndex,
            batchKg = batchKg,
            powerKw = powerKw,
            areaM2 = areaM2,
            rimSpeedMps = rimSpeedMps,
            gradeLabel = gradeOf(capacityIndex).label
        )
    }

    /** 能力评级：按指数阈值落四档；阈值只反映相对松紧，不代表绝对产量承诺。 */
    private fun gradeOf(capacityIndex: Double): RicehullerFormGrade {
        return when {
            capacityIndex >= GRADE_OVER_MIN -> RicehullerFormGrade.OVER
            capacityIndex >= GRADE_TIGHT_MIN -> RicehullerFormGrade.TIGHT
            capacityIndex >= GRADE_STEADY_MIN -> RicehullerFormGrade.STEADY
            else -> RicehullerFormGrade.LOOSE
        }
    }

    /** 逐字段判定：三项入参分别给合法标记与 NaN 标记，供表单逐格提示。 */
    private fun buildReport(spec: RicehullerFormSpec): RicehullerFormFieldReport {
        val dNaN = spec.diameterMm.isNaN()
        val lNaN = spec.layerThicknessMm.isNaN()
        val rNaN = spec.rotationRpm.isNaN()
        val dValid = !dNaN &&
            spec.diameterMm >= FORM_DIAMETER_MIN_MM &&
            spec.diameterMm <= FORM_DIAMETER_MAX_MM
        val lValid = !lNaN &&
            spec.layerThicknessMm >= FORM_LAYER_MIN_MM &&
            spec.layerThicknessMm <= FORM_LAYER_MAX_MM
        val rValid = !rNaN &&
            spec.rotationRpm >= FORM_RPM_MIN &&
            spec.rotationRpm <= FORM_RPM_MAX
        return RicehullerFormFieldReport(dValid, lValid, rValid, dNaN, lNaN, rNaN)
    }

    /** 余量比例：单项距下限/上限的差值除以限值，0 表示贴住限值，越大越宽松。 */
    private fun computeMargin(spec: RicehullerFormSpec): RicehullerFormMargin {
        return RicehullerFormMargin(
            diameterLoRatio = (spec.diameterMm - FORM_DIAMETER_MIN_MM) / FORM_DIAMETER_MIN_MM,
            diameterHiRatio = (FORM_DIAMETER_MAX_MM - spec.diameterMm) / FORM_DIAMETER_MAX_MM,
            layerLoRatio = (spec.layerThicknessMm - FORM_LAYER_MIN_MM) / FORM_LAYER_MIN_MM,
            layerHiRatio = (FORM_LAYER_MAX_MM - spec.layerThicknessMm) / FORM_LAYER_MAX_MM,
            rpmLoRatio = (spec.rotationRpm - FORM_RPM_MIN) / FORM_RPM_MIN,
            rpmHiRatio = (FORM_RPM_MAX - spec.rotationRpm) / FORM_RPM_MAX
        )
    }

    /** 贴边判定：任一单项余量比例落在 5% 带宽内即视为选型偏紧，状态降为 Degraded。 */
    private fun isNearEdge(margin: RicehullerFormMargin): Boolean {
        return margin.diameterLoRatio <= NEAR_EDGE_RATIO ||
            margin.diameterHiRatio <= NEAR_EDGE_RATIO ||
            margin.layerLoRatio <= NEAR_EDGE_RATIO ||
            margin.layerHiRatio <= NEAR_EDGE_RATIO ||
            margin.rpmLoRatio <= NEAR_EDGE_RATIO ||
            margin.rpmHiRatio <= NEAR_EDGE_RATIO
    }

    /** 最近一次折算结果；未评估时返回确定零值，供统计与测试读取。 */
    fun latest(): RicehullerFormOutcome = lastOutcome

    /** 最近一次单项余量报告；未评估时返回确定零值。 */
    fun latestMargin(): RicehullerFormMargin = lastMargin

    /** 最近一次逐字段判定报告；未评估时返回确定零值。 */
    fun latestReport(): RicehullerFormFieldReport = lastReport

    /** 累计评估条数。 */
    fun sampleCount(): Int = evaluatedCount

    /** 生成当前统计快照；统计件为纯 data class，不手写 copy/equals/hashCode。 */
    fun stats(): RicehullerFormStats = RicehullerFormStats(
        samples = evaluatedCount,
        okSamples = evaluatedCount - failedCount,
        failedSamples = failedCount,
        totalCapacityIndex = totalCapacity,
        maxCapacityIndex = maxCapacity,
        lastCapacityIndex = lastOutcome.capacityIndex
    )

    /** 复位：计数与累计值清零，最近结果退回确定零值；幂等，重复调用结果一致。 */
    fun reset() {
        evaluatedCount = 0
        failedCount = 0
        totalCapacity = 0.0
        maxCapacity = 0.0
        lastOutcome = zeroOutcome()
        lastMargin = zeroMargin()
        lastReport = zeroReport()
    }

    private fun zeroOutcome(): RicehullerFormOutcome = RicehullerFormOutcome(
        errCode = RicehullerFormErr.OK.code,
        errLabel = RicehullerFormErr.OK.label,
        capacityIndex = 0.0,
        batchKg = 0.0,
        powerKw = 0.0,
        areaM2 = 0.0,
        rimSpeedMps = 0.0,
        gradeLabel = RicehullerFormGrade.LOOSE.label
    )

    private fun zeroReport(): RicehullerFormFieldReport = RicehullerFormFieldReport(
        diameterValid = false,
        layerValid = false,
        rpmValid = false,
        diameterIsNaN = false,
        layerIsNaN = false,
        rpmIsNaN = false
    )

    private fun zeroMargin(): RicehullerFormMargin = RicehullerFormMargin(
        diameterLoRatio = 0.0,
        diameterHiRatio = 0.0,
        layerLoRatio = 0.0,
        layerHiRatio = 0.0,
        rpmLoRatio = 0.0,
        rpmHiRatio = 0.0
    )
}
