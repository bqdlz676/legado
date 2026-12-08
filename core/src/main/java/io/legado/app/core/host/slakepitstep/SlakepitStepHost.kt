package io.legado.app.core.host.slakepitstep

// 宿主件：只维护落阶状态与事件投递；非法读数走 Failed 与错误码，不抛异常。
// 边界归属写死：恰在边界值上归入低阶（当前阶），理由见 classifyByTemperature 注释。

/** 煅烧分阶宿主：按窑温判定当前工艺阶、温区边界、建议停留时长与热工分区。
 * 为什么这样做：读数只进事件、落阶与边界归属收口在本类，非法值走确定错误码不抛异常；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 */
class SlakepitStepHost {

    private var state: SlakepitStepState = SlakepitStepState.Idle

    private var readyCount: Int = 0
    private var failedCount: Int = 0
    private var quarryCount: Int = 0
    private var loadingCount: Int = 0
    private var ignitionCount: Int = 0
    private var calcinationCount: Int = 0
    private var dischargeCount: Int = 0
    private var ambientCount: Int = 0
    private var risingCount: Int = 0
    private var soakingCount: Int = 0
    private var coolingCount: Int = 0
    private var invalidTemperatureCount: Int = 0
    private var outOfRangeCount: Int = 0

    /** 当前状态只读暴露。 */
    fun state(): SlakepitStepState = state

    /** 事件入口：分发到落阶判定或复位。 */
    fun dispatch(event: SlakepitStepEvent): SlakepitStepState = when (event) {
        is SlakepitStepEvent.Classify -> classify(event.spec)
        SlakepitStepEvent.Reset -> reset()
    }

    /** 判定入口：先校验量程，再按温区落阶；非法读数落 Failed。 */
    private fun classify(spec: SlakepitStepSpec): SlakepitStepState {
        val code = validate(spec.temperatureC)
        return if (code == SlakepitCode.Ok) {
            val step = classifyByTemperature(spec.temperatureC)
            val low = bandLow(step)
            val high = bandHigh(step)
            val result = SlakepitStepResult(
                step = step,
                temperatureC = spec.temperatureC,
                bandLow = low,
                bandHigh = high,
                suggestedHoldMin = holdMinutes(step),
                heatZone = heatZone(step),
                stageIndex = stageIndex(step),
                bandPosition = bandPosition(spec.temperatureC, low, high),
                fuelLoad = fuelLoad(step),
                code = code
            )
            state = SlakepitStepState.Ready(spec, result)
            readyCount += 1
            recordStep(step)
            recordZone(result.heatZone)
            state
        } else {
            state = SlakepitStepState.Failed(spec, code)
            failedCount += 1
            if (code == SlakepitCode.InvalidTemperature) invalidTemperatureCount += 1
            else outOfRangeCount += 1
            state
        }
    }

    /** 校验：NaN 先拦，再查量程；NaN 不参与大小比较，必须单独判。 */
    private fun validate(temperatureC: Double): SlakepitCode {
        if (temperatureC.isNaN()) return SlakepitCode.InvalidTemperature
        if (temperatureC < SlakepitStepConst.MIN_TEMP ||
            temperatureC > SlakepitStepConst.MAX_TEMP
        ) {
            return SlakepitCode.OutOfRange
        }
        return SlakepitCode.Ok
    }

    /**
     * 落阶判定（边界值归低阶）：
     * 40 / 200 / 600 / 1000 四个边界点都计入其下方那一阶。
     * 理由：现场测温存在滞后与仪表抖动，压线时先留在当前阶观察片刻，
     * 可避免温度在阈值附近波动导致阶位反复横跳；若归高阶，抖一下就进位，
     * 工艺记录会出现大量来回跳变的伪阶。
     */
    private fun classifyByTemperature(temperatureC: Double): SlakepitStep = when {
        temperatureC <= SlakepitStepConst.BOUND_QUARRY -> SlakepitStep.QUARRY
        temperatureC <= SlakepitStepConst.BOUND_LOADING -> SlakepitStep.LOADING
        temperatureC <= SlakepitStepConst.BOUND_IGNITION -> SlakepitStep.IGNITION
        temperatureC <= SlakepitStepConst.BOUND_CALCINATION -> SlakepitStep.CALCINATION
        else -> SlakepitStep.DISCHARGE
    }

    /** 各阶温区下界：开区间一侧取上一档边界，便于回显本阶温度跨度。 */
    private fun bandLow(step: SlakepitStep): Double = when (step) {
        SlakepitStep.QUARRY -> SlakepitStepConst.MIN_TEMP
        SlakepitStep.LOADING -> SlakepitStepConst.BOUND_QUARRY
        SlakepitStep.IGNITION -> SlakepitStepConst.BOUND_LOADING
        SlakepitStep.CALCINATION -> SlakepitStepConst.BOUND_IGNITION
        SlakepitStep.DISCHARGE -> SlakepitStepConst.BOUND_CALCINATION
    }

    /** 各阶温区上界：闭区间一侧取本档边界，出灰阶封顶到量程上限。 */
    private fun bandHigh(step: SlakepitStep): Double = when (step) {
        SlakepitStep.QUARRY -> SlakepitStepConst.BOUND_QUARRY
        SlakepitStep.LOADING -> SlakepitStepConst.BOUND_LOADING
        SlakepitStep.IGNITION -> SlakepitStepConst.BOUND_IGNITION
        SlakepitStep.CALCINATION -> SlakepitStepConst.BOUND_CALCINATION
        SlakepitStep.DISCHARGE -> SlakepitStepConst.MAX_TEMP
    }

    /** 建议停留时长：按工艺阶给经验分钟数；采石阶不占窑内工时。 */
    private fun holdMinutes(step: SlakepitStep): Long = when (step) {
        SlakepitStep.QUARRY -> SlakepitStepConst.HOLD_QUARRY_MIN
        SlakepitStep.LOADING -> SlakepitStepConst.HOLD_LOADING_MIN
        SlakepitStep.IGNITION -> SlakepitStepConst.HOLD_IGNITION_MIN
        SlakepitStep.CALCINATION -> SlakepitStepConst.HOLD_CALCINATION_MIN
        SlakepitStep.DISCHARGE -> SlakepitStepConst.HOLD_DISCHARGE_MIN
    }

    /** 热工分区：备料装窑为常温，点火为升温，煅烧为保温，出灰为冷却。 */
    private fun heatZone(step: SlakepitStep): HeatZone = when (step) {
        SlakepitStep.QUARRY -> HeatZone.AMBIENT
        SlakepitStep.LOADING -> HeatZone.AMBIENT
        SlakepitStep.IGNITION -> HeatZone.RISING
        SlakepitStep.CALCINATION -> HeatZone.SOAKING
        SlakepitStep.DISCHARGE -> HeatZone.COOLING
    }

    /** 阶序编号：采石为一，顺次到出灰为五，便于记录煅烧走到第几步。 */
    private fun stageIndex(step: SlakepitStep): Int = when (step) {
        SlakepitStep.QUARRY -> 1
        SlakepitStep.LOADING -> 2
        SlakepitStep.IGNITION -> 3
        SlakepitStep.CALCINATION -> 4
        SlakepitStep.DISCHARGE -> 5
    }

    /**
     * 阶内位置：当前温度在本阶温区中的相对位置，零到一之间；
     * 温区跨度为零时（理论上不出现）兜底取零，避免除零。
     */
    private fun bandPosition(temperatureC: Double, low: Double, high: Double): Double {
        val span = high - low
        if (span <= SlakepitStepConst.FUEL_LOAD_STEP) return 0.0
        val raw = (temperatureC - low) / span
        return when {
            raw < 0.0 -> 0.0
            raw > 1.0 -> 1.0
            else -> raw
        }
    }

    /** 燃料负荷：基础负荷随阶序叠加阶跃，越接近保温段火力越足。 */
    private fun fuelLoad(step: SlakepitStep): Double {
        val index = stageIndex(step)
        return SlakepitStepConst.FUEL_LOAD_BASE +
            index * SlakepitStepConst.FUEL_LOAD_STEP
    }

    /** 成功落阶后按阶位分账，便于统计各阶停留次数。 */
    private fun recordStep(step: SlakepitStep) {
        when (step) {
            SlakepitStep.QUARRY -> quarryCount += 1
            SlakepitStep.LOADING -> loadingCount += 1
            SlakepitStep.IGNITION -> ignitionCount += 1
            SlakepitStep.CALCINATION -> calcinationCount += 1
            SlakepitStep.DISCHARGE -> dischargeCount += 1
        }
    }

    /** 热工分区另立一账，便于看火判断全程是升温多还是保温多。 */
    private fun recordZone(zone: HeatZone) {
        when (zone) {
            HeatZone.AMBIENT -> ambientCount += 1
            HeatZone.RISING -> risingCount += 1
            HeatZone.SOAKING -> soakingCount += 1
            HeatZone.COOLING -> coolingCount += 1
        }
    }

    /** 复位：状态回 Idle，计数清零；重复复位保持空态。 */
    private fun reset(): SlakepitStepState {
        state = SlakepitStepState.Idle
        readyCount = 0
        failedCount = 0
        quarryCount = 0
        loadingCount = 0
        ignitionCount = 0
        calcinationCount = 0
        dischargeCount = 0
        ambientCount = 0
        risingCount = 0
        soakingCount = 0
        coolingCount = 0
        invalidTemperatureCount = 0
        outOfRangeCount = 0
        return state
    }

    /** 产出当前统计快照。 */
    fun snapshot(): SlakepitStepStats = SlakepitStepStats(
        readyCount = readyCount,
        failedCount = failedCount,
        quarryCount = quarryCount,
        loadingCount = loadingCount,
        ignitionCount = ignitionCount,
        calcinationCount = calcinationCount,
        dischargeCount = dischargeCount,
        ambientCount = ambientCount,
        risingCount = risingCount,
        soakingCount = soakingCount,
        coolingCount = coolingCount,
        invalidTemperatureCount = invalidTemperatureCount,
        outOfRangeCount = outOfRangeCount
    )
}
