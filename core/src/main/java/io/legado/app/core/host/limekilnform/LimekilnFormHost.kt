package io.legado.app.core.host.limekilnform

// 宿主件：只维护 State 与事件投递，不做持久化、不接触平台接口、不读外部时钟。
// 非法入参走 Failed 状态与错误码，全程不抛异常；除法前先保证分母非零。

/** 窑体形制宿主：接收规格，返回容积 / 密度 / 受热面 / 层数 / 通风 / 分段燃料 / 出灰结果。 */
class LimekilnFormHost {

    private var state: LimekilnFormState = LimekilnFormState.Idle

    // 内部累计计数：Host 私有，外部只能通过快照读取，避免计数被并发改写。
    private var readyCount: Int = 0
    private var failedCount: Int = 0
    private var invalidDiameterCount: Int = 0
    private var invalidHeightCount: Int = 0
    private var invalidChargeCount: Int = 0
    private var looseDensityCount: Int = 0
    private var idealDensityCount: Int = 0
    private var tightDensityCount: Int = 0

    /** 当前状态：只读暴露，外部无法直接替换状态对象。 */
    fun state(): LimekilnFormState = state

    /**
     * 事件入口：按事件类型分发到评估或复位；返回迁移后的最新状态。
     * 为什么校验、容积折算与密度分档收口在本入口：口径/高度/装料的先后拦截顺序与各项派生量只随本入口推进，
     * 外部不就地改规格，保证同一规格重复评估结果一致，复位回空闲态而累计计数随批次清零。
     */
    fun dispatch(event: LimekilnFormEvent): LimekilnFormState = when (event) {
        is LimekilnFormEvent.Evaluate -> evaluate(event.spec)
        LimekilnFormEvent.Reset -> reset()
    }

    /** 评估入口：先校验后计算；校验不通过落 Failed，不计成功计数。 */
    private fun evaluate(spec: LimekilnFormSpec): LimekilnFormState {
        val code = validate(spec)
        return if (code == LimekilnFormCode.Ok) {
            val result = compute(spec)
            state = LimekilnFormState.Ready(spec, result)
            readyCount += 1
            recordBand(result.densityBand)
            state
        } else {
            state = LimekilnFormState.Failed(spec, code)
            failedCount += 1
            recordFailure(code)
            state
        }
    }

    /**
     * 校验顺序：先直径、再高度、最后装料量。
     * 为什么先查直径：容积由半径起算，口径缺失时后续高度、装料量再合法也无意义，
     * 短路返回可以避免在非法口径上继续做无依据的折比。
     */
    private fun validate(spec: LimekilnFormSpec): LimekilnFormCode {
        if (isDiameterInvalid(spec.diameterM)) return LimekilnFormCode.InvalidDiameter
        if (isHeightInvalid(spec.heightM)) return LimekilnFormCode.InvalidHeight
        if (isChargeInvalid(spec.chargeTons)) return LimekilnFormCode.InvalidCharge
        return LimekilnFormCode.Ok
    }

    /** 口径校验：NaN 单独判，再查上下限；下限取值合法，NaN 参与大小比较恒为假，不能合并写法。 */
    private fun isDiameterInvalid(value: Double): Boolean {
        if (value.isNaN()) return true
        return value < LimekilnFormConst.MIN_DIAMETER_M ||
            value > LimekilnFormConst.MAX_DIAMETER_M
    }

    /** 高度校验：同口径思路，NaN 先拦，再查量程；下限取值合法。 */
    private fun isHeightInvalid(value: Double): Boolean {
        if (value.isNaN()) return true
        return value < LimekilnFormConst.MIN_HEIGHT_M ||
            value > LimekilnFormConst.MAX_HEIGHT_M
    }

    /** 装料校验：零料与超载都不成立；允许恰好等于下限的空装料走 Failed 提示。 */
    private fun isChargeInvalid(value: Double): Boolean {
        if (value.isNaN()) return true
        return value < LimekilnFormConst.MIN_CHARGE_TONS ||
            value > LimekilnFormConst.MAX_CHARGE_TONS
    }

    /**
     * 计算成立时才走到这里，三项入参均已非 NaN、非非正，因此半径与高度不会触发除零。
     * 容积按竖窑圆柱近似：V = π · (D/2)² · H；窑壁斜度、壁厚与死料区不在本注记口径内。
     */
    private fun compute(spec: LimekilnFormSpec): LimekilnFormResult {
        val radiusM = spec.diameterM / 2.0
        val volume = Math.PI * radiusM * radiusM * spec.heightM

        // 装料密度：吨料每立方米窑容，用于判断装填是偏松还是偏紧；
        // 容积已由合法口径算出，分母不会为零。
        val chargeDensity = spec.chargeTons / volume
        val band = classifyDensity(chargeDensity)

        // 受热面积近似：侧壁 π D H 加上下两个底圆 π r²，用于估算散热与焙透面；
        // 仅作工艺注记，不替代窑炉热工设计。
        val sideArea = Math.PI * spec.diameterM * spec.heightM
        val baseArea = Math.PI * radiusM * radiusM
        val surfaceArea = sideArea + 2.0 * baseArea

        // 码放层数：窑高折算单层石料高度后向下取整；至少一层，避免空窑出现零层。
        val layers = estimateLayers(spec.heightM)

        // 通风截面：底截面乘孔隙率，代表烟气可通行的有效面积。
        val airSection = baseArea * LimekilnFormConst.AIR_POROSITY

        // 燃料随窑容走：装填空间越大，点火后维持煅烧温区所需燃料越多。
        val fuelTotal = volume * LimekilnFormConst.FUEL_PER_CUBIC_M
        // 燃料分两段：点火段焙透窑体，保温段维持分解温区，两段此消彼长。
        val fuelIgnition = fuelTotal * LimekilnFormConst.FUEL_IGNITION_SHARE
        val fuelHold = fuelTotal - fuelIgnition

        // 出灰量按装料量乘出灰率；容积只决定能不能装下，不直接折灰，避免以容代料重复计算。
        val output = spec.chargeTons * LimekilnFormConst.YIELD_RATIO
        // 单层出灰：总出灰按层数平摊，层数已兜底为至少一，分母不会为零。
        val perLayerOutput = output / layers
        // 灰渣折量：泥土、燧石与未烧透心料，从装料中剥离，不并入成品灰。
        val slag = spec.chargeTons * LimekilnFormConst.SLAG_RATIO

        // 单窑周期：基准耗时加窑高附加；窑越高贯通料层越久。
        val cycleHours = estimateCycleHours(spec.heightM)
        // 年循环窑次：全年可用工时除以单窑周期；周期已兜底为正数，分母不为零。
        val annualCycles = LimekilnFormConst.ANNUAL_AVAILABLE_HOURS / cycleHours
        // 折标煤：本地杂煤按系数换算，便于不同窑期燃料口径对齐。
        val standardCoal = fuelTotal * LimekilnFormConst.COAL_EQUIVALENT
        // 石料松方质量：窑容乘松方密度，代表装满一窑的石料总量。
        val bulkStone = volume * LimekilnFormConst.STONE_BULK_DENSITY
        // 装填比：实际装料占松方石料的比例，小于一为未装满，大于一为压实超载提示。
        val fillRatio = spec.chargeTons / bulkStone
        // 单位容积出灰：每吨窑容产出的成品灰，用于横向比较窑效。
        val outputPerCubicM = output / volume
        // 单层料厚：窑高平摊到各层，层数已兜底为至少一，分母不为零。
        val layerThickness = spec.heightM / layers

        return LimekilnFormResult(
            volumeCubicM = volume,
            chargeDensity = chargeDensity,
            densityBand = band,
            surfaceAreaSqm = surfaceArea,
            layers = layers,
            airSectionSqm = airSection,
            fuelTons = fuelTotal,
            fuelIgnitionTons = fuelIgnition,
            fuelHoldTons = fuelHold,
            outputTons = output,
            perLayerOutput = perLayerOutput,
            slagTons = slag,
            cycleHours = cycleHours,
            annualCycles = annualCycles,
            standardCoalTons = standardCoal,
            bulkStoneTons = bulkStone,
            fillRatio = fillRatio,
            outputPerCubicM = outputPerCubicM,
            layerThicknessM = layerThickness,
            sideAreaSqm = sideArea,
            baseAreaSqm = baseArea,
            code = LimekilnFormCode.Ok
        )
    }

    /** 周期估算：基准小时加每米窑高附加；下限保底一窑，避免周期为零或负。 */
    private fun estimateCycleHours(heightM: Double): Double {
        val raw = LimekilnFormConst.CYCLE_BASE_HOURS +
            heightM * LimekilnFormConst.CYCLE_HOUR_PER_M
        return if (raw < 1.0) 1.0 else raw
    }

    /** 密度分档：落在经验区间为适中，低于下限偏松，高于上限偏紧；边界值归入适中。 */
    private fun classifyDensity(density: Double): DensityBand {
        return when {
            density < LimekilnFormConst.IDEAL_DENSITY_LOW -> DensityBand.LOOSE
            density > LimekilnFormConst.IDEAL_DENSITY_HIGH -> DensityBand.TIGHT
            else -> DensityBand.IDEAL
        }
    }

    /** 层数估算：窑高除以单层折算高度，向下取整；下限一层，防止除零与零层。 */
    private fun estimateLayers(heightM: Double): Int {
        val raw = (heightM / LimekilnFormConst.STONE_LAYER_HEIGHT_M).toInt()
        return if (raw < 1) 1 else raw
    }

    /** 密度档分账：便于统计装填偏松、适中、偏紧各占多少窑次。 */
    private fun recordBand(band: DensityBand) {
        when (band) {
            DensityBand.LOOSE -> looseDensityCount += 1
            DensityBand.IDEAL -> idealDensityCount += 1
            DensityBand.TIGHT -> tightDensityCount += 1
        }
    }

    /** 失败计数按错误码分账，便于上层区分口径、高度还是装料量越界。 */
    private fun recordFailure(code: LimekilnFormCode) {
        when (code) {
            LimekilnFormCode.InvalidDiameter -> invalidDiameterCount += 1
            LimekilnFormCode.InvalidHeight -> invalidHeightCount += 1
            LimekilnFormCode.InvalidCharge -> invalidChargeCount += 1
            LimekilnFormCode.Ok -> Unit
        }
    }

    /** 复位：状态回 Idle，计数清零；复位不抛异常，重复复位保持空态。 */
    private fun reset(): LimekilnFormState {
        state = LimekilnFormState.Idle
        readyCount = 0
        failedCount = 0
        invalidDiameterCount = 0
        invalidHeightCount = 0
        invalidChargeCount = 0
        looseDensityCount = 0
        idealDensityCount = 0
        tightDensityCount = 0
        return state
    }

    /** 产出当前统计快照：不可变 data class，外部拿到后改不动内部计数。 */
    fun snapshot(): LimekilnFormStats = LimekilnFormStats(
        readyCount = readyCount,
        failedCount = failedCount,
        invalidDiameterCount = invalidDiameterCount,
        invalidHeightCount = invalidHeightCount,
        invalidChargeCount = invalidChargeCount,
        looseDensityCount = looseDensityCount,
        idealDensityCount = idealDensityCount,
        tightDensityCount = tightDensityCount
    )
}
