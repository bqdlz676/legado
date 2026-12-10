package io.legado.app.core.host.hammerheadblank

import kotlin.math.max
import kotlin.math.min

/**
 * 病态输入兜底器（纯 JVM：不读时钟、不做 IO、不持线程）。
 *
 * 兜底口径：
 * 1. 三项入参各自净化——NaN 托零并记全参兜底，负值托零，超量程封顶，过微托底；
 * 2. 净化后再算熔铜量、炉温峰值、单位锤击变形量；
 * 3. 回执全字段非 null、全字段有限，任何路径不抛异常。
 */
class HammerheadblankHost(
    private val constants: BlankConstants = BlankConstants.DEFAULT
) {

    /** 最近一次兜底回执；初始为空场景零值快照，字段永不为 null。 */
    private var lastOutcome: BlankOutcome = initialOutcome()

    /** 当前快照只读出口。 */
    val state: BlankOutcome
        get() = lastOutcome

    /**
     * 按场景造标准病态案卷：六类边界各有确定入参，测试与上层都从这里取口径。
     * 为什么案卷在 Host 内造：场景与入参的对应关系是本包契约的一部分，集中维护不散到调用方。
     */
    fun caseFor(scenario: BlankScenario): BlankCase = when (scenario) {
        BlankScenario.EMPTY_CRUCIBLE -> BlankCase(scenario, 0.0, 0.0, constants.anvilRefArea)
        BlankScenario.ZERO_AIRFLOW -> BlankCase(scenario, 10.0, 0.0, constants.anvilRefArea)
        BlankScenario.NEGATIVE_ANVIL -> BlankCase(scenario, 10.0, 20.0, -3.0)
        BlankScenario.ALL_NAN -> BlankCase(scenario, Double.NaN, Double.NaN, Double.NaN)
        BlankScenario.HUGE -> BlankCase(scenario, 1.0e15, 1.0e15, 1.0e15)
        BlankScenario.TINY -> BlankCase(scenario, 1.0e-12, 1.0e-12, 1.0e-12)
    }

    /**
     * 主入口：接收病态案卷，返回确定兜底回执。
     * 同案卷重复 resolve 结果一致：净化与计算均为纯函数，幂等可重放。
     */
    fun resolve(case: BlankCase): BlankOutcome {
        val vol = sanitize(case.volumeLiters, BlankErrorCode.VOLUME_NAN, BlankErrorCode.VOLUME_NEGATIVE)
        val air = sanitize(case.airflow, BlankErrorCode.AIRFLOW_NAN, BlankErrorCode.AIRFLOW_NEGATIVE)
        val anvil = sanitize(case.anvilArea, BlankErrorCode.ANVIL_NAN, BlankErrorCode.ANVIL_NEGATIVE)
        val mass = copperMass(vol.value)
        val temp = peakTemp(air.value)
        val deform = deformation(anvil.value, temp)
        val level = max(max(vol.level, air.level), anvil.level)
        val code = heaviest(vol.code, air.code, anvil.code)
        val outcome = BlankOutcome(
            scenario = case.scenario,
            copperMassKg = mass,
            peakTempC = temp,
            deformationPerBlow = deform,
            sanitizedVolume = vol.value,
            sanitizedAirflow = air.value,
            sanitizedAnvil = anvil.value,
            fallbackLevel = level,
            errorCode = code,
            message = messageFor(case.scenario, code)
        )
        lastOutcome = outcome
        return outcome
    }

    /** 单参数净化结果：净化值、错误码、回退级别（0 正常 / 1 单参回退 / 2 全参兜底）。 */
    private data class Sanitized(val value: Double, val code: BlankErrorCode, val level: Int)

    /**
     * 单参数净化：NaN → 托零（级别 2）；负值 → 托零（级别 1）；超巨 → 封顶；过微 → 托底；其余原样。
     * 为什么 NaN 先判：NaN 与大小比较恒为 false，先判负值会漏网；NaN 进乘法会把派生量整条染坏。
     */
    private fun sanitize(
        raw: Double,
        nanCode: BlankErrorCode,
        negativeCode: BlankErrorCode
    ): Sanitized {
        if (raw.isNaN()) return Sanitized(0.0, nanCode, 2)
        if (raw < 0.0) return Sanitized(0.0, negativeCode, 1)
        if (raw > constants.hugeCap) return Sanitized(constants.hugeCap, BlankErrorCode.CLAMPED_HUGE, 1)
        if (raw > 0.0 && raw < constants.tinyFloor) return Sanitized(constants.tinyFloor, BlankErrorCode.FLOORED_TINY, 1)
        return Sanitized(raw, BlankErrorCode.OK, 0)
    }

    /**
     * 三项错误码取最重一档：按严重度表从前往后比，先命中者为主码。
     * 为什么要排严重度：一条案卷可能同时踩负值与封顶，上层提示只需点出最需要处理的那一类。
     */
    private fun heaviest(a: BlankErrorCode, b: BlankErrorCode, c: BlankErrorCode): BlankErrorCode {
        val order = listOf(
            BlankErrorCode.VOLUME_NAN,
            BlankErrorCode.AIRFLOW_NAN,
            BlankErrorCode.ANVIL_NAN,
            BlankErrorCode.VOLUME_NEGATIVE,
            BlankErrorCode.AIRFLOW_NEGATIVE,
            BlankErrorCode.ANVIL_NEGATIVE,
            BlankErrorCode.CLAMPED_HUGE,
            BlankErrorCode.FLOORED_TINY,
            BlankErrorCode.OK
        )
        val picked = listOf(a, b, c)
        return order.first { picked.contains(it) }
    }

    /** 熔铜量 = 净化容积 × 装填率 × 铜密度；容积托零后质量自然为零。 */
    private fun copperMass(volume: Double): Double =
        volume * constants.fillRate * constants.copperDensityKgPerL

    /** 炉温峰值 = 熔点 + 净化风量 × 温升系数，封顶截断；风量托零后温度停在熔点。 */
    private fun peakTemp(airflow: Double): Double {
        val raised = constants.meltingPointC + airflow * constants.airflowPerDegree
        return min(raised, constants.tempCapC)
    }

    /** 单位锤击变形量：砧面托零后变形回退零，不做除零；否则按升温系数与砧面反比折算。 */
    private fun deformation(anvilArea: Double, peakTemp: Double): Double {
        if (anvilArea <= 0.0) return 0.0
        val heatFactor = 1.0 + ((peakTemp - constants.meltingPointC) / 200.0).coerceIn(0.0, 0.6)
        val areaRatio = constants.anvilRefArea / anvilArea
        return constants.baseDeformation * heatFactor * areaRatio
    }

    /** 场景与主码拼中文说明：文案只做展示，判定以枚举码为准。 */
    private fun messageFor(scenario: BlankScenario, code: BlankErrorCode): String = when (scenario) {
        BlankScenario.EMPTY_CRUCIBLE -> "空坩埚：无料可熔，派生量回退零值"
        BlankScenario.ZERO_AIRFLOW -> "零风量：炉温停在熔点，可锻性不足"
        BlankScenario.NEGATIVE_ANVIL -> "负砧面已托零，变形量回退零值"
        BlankScenario.ALL_NAN -> "全 NaN 已托零，按空炉兜底"
        BlankScenario.HUGE -> "极巨数值已封顶到合理量程"
        BlankScenario.TINY -> "极微数值已托底到合理量程"
    } + if (code != BlankErrorCode.OK) "（${code.name}）" else ""

    /** 全部场景清单：供上层遍历六类边界做回归，避免漏挂某一类兜底。 */
    fun allScenarios(): List<BlankScenario> = BlankScenario.values().toList()

    /**
     * 回执有限性判定：三项派生量与三项净化值都必须有限。
     * 为什么对外暴露：上层在接入新数据源时可复用同一口径核对回执，不必另写一遍有限性检查。
     */
    fun isFinite(outcome: BlankOutcome): Boolean = listOf(
        outcome.copperMassKg,
        outcome.peakTempC,
        outcome.deformationPerBlow,
        outcome.sanitizedVolume,
        outcome.sanitizedAirflow,
        outcome.sanitizedAnvil
    ).all { it.isFinite() }

    /** 回退级别说明：按序号映射到档位枚举，序号越界回退单参回退，不返回 null。 */
    fun fallbackLabel(outcome: BlankOutcome): String = when (outcome.fallbackLevel) {
        FallbackLevel.NORMAL.rank -> FallbackLevel.NORMAL.label
        FallbackLevel.FULL.rank -> FallbackLevel.FULL.label
        else -> FallbackLevel.SINGLE.label
    }

    /** 初始零值快照：尚未兜底时场景取空坩埚占位，派生量为零。 */
    private fun initialOutcome(): BlankOutcome = BlankOutcome(
        scenario = BlankScenario.EMPTY_CRUCIBLE,
        copperMassKg = 0.0,
        peakTempC = 0.0,
        deformationPerBlow = 0.0,
        sanitizedVolume = 0.0,
        sanitizedAirflow = 0.0,
        sanitizedAnvil = 0.0,
        fallbackLevel = 0,
        errorCode = BlankErrorCode.OK,
        message = "尚未兜底"
    )
}
