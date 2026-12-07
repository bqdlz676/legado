package io.legado.app.core.host.limekilnform

// 本包只做石灰窑体形制的工艺注记：由窑径、窑高、装料量推算装窑容积、
// 装料密度、受热面积、码放层数、通风截面、分段燃料、单窑出灰与灰渣折量；
// 不触碰窑器、窑具、窑变等其他门类，也不读外部数据。
// 纯 JVM 口径：无平台依赖、无随机、无系统钟，所有时间由入参带入。

/** 错误码：越界或非法入参一律返回确定码，不抛异常；禁除零由 Host 层在取数前拦截。 */
sealed class LimekilnFormCode {
    /** 入参有效，计算成立。 */
    data object Ok : LimekilnFormCode()

    /** 窑径为 NaN、零或非正数：窑体没有口径，容积无从谈起。 */
    data object InvalidDiameter : LimekilnFormCode()

    /** 窑高为 NaN、零或非正数：竖向尺度缺失，圆柱容积无法闭合。 */
    data object InvalidHeight : LimekilnFormCode()

    /** 装料量为 NaN，或低于下限、高于上限：空窑与超载都不参与出灰推算。 */
    data object InvalidCharge : LimekilnFormCode()
}

/** 装填密度档位：偏松说明窑容闲置，偏紧说明透气性受压，适中为经验区间。 */
enum class DensityBand(val label: String) {
    /** 密度低于经验下限：料层偏松，热量易窜。 */
    LOOSE("偏松"),

    /** 密度落在经验区间：装填与透气兼顾。 */
    IDEAL("适中"),

    /** 密度高于经验上限：料层偏紧，烟气难下。 */
    TIGHT("偏紧")
}

/** 输入规格：窑径与窑高单位米，装料量单位吨。字段只读，避免宿主外部改写。 */
data class LimekilnFormSpec(
    val diameterM: Double,
    val heightM: Double,
    val chargeTons: Double
)

/**
 * 计算结果：容积、密度、受热面、层数、通风截面、分段燃料、出灰与灰渣全部落库；
 * 非法时取兜底零值并带错误码。各项口径见 Host 注释。
 */
data class LimekilnFormResult(
    val volumeCubicM: Double,
    val chargeDensity: Double,
    val densityBand: DensityBand,
    val surfaceAreaSqm: Double,
    val layers: Int,
    val airSectionSqm: Double,
    val fuelTons: Double,
    val fuelIgnitionTons: Double,
    val fuelHoldTons: Double,
    val outputTons: Double,
    val perLayerOutput: Double,
    val slagTons: Double,
    val cycleHours: Double,
    val annualCycles: Double,
    val standardCoalTons: Double,
    val bulkStoneTons: Double,
    val fillRatio: Double,
    val outputPerCubicM: Double,
    val layerThicknessM: Double,
    val sideAreaSqm: Double,
    val baseAreaSqm: Double,
    val code: LimekilnFormCode
)

/** 宿主状态机：空闲 → 已评估 / 失败态；事件由 Host 层投递，状态不可被外部直接构造覆盖。 */
sealed class LimekilnFormState {
    /** 尚未收到任何有效规格。 */
    data object Idle : LimekilnFormState()

    /** 计算完成，携带结果与最近一次规格，便于上层回显。 */
    data class Ready(val spec: LimekilnFormSpec, val result: LimekilnFormResult) : LimekilnFormState()

    /** 入参非法，携带错误码与原始规格，便于定位是哪一项越界。 */
    data class Failed(val spec: LimekilnFormSpec, val code: LimekilnFormCode) : LimekilnFormState()
}

/** 宿主可接收的事件；Host 只做状态迁移，不做副作用。 */
sealed class LimekilnFormEvent {
    /** 提交一组窑体形制参数请求评估。 */
    data class Evaluate(val spec: LimekilnFormSpec) : LimekilnFormEvent()

    /** 复位到空闲态并清空累计。 */
    data object Reset : LimekilnFormEvent()
}

/** 工艺常数：取值依据传统竖窑经验注记，仅作估算口径，不替代现场实测。 */
object LimekilnFormConst {
    /** 窑径下限：小于此值按土穴口径处理，不纳入标准竖窑推算。 */
    const val MIN_DIAMETER_M: Double = 0.1

    /** 窑径上限：超过此值视为超大窑体，本注记口径不再外推。 */
    const val MAX_DIAMETER_M: Double = 30.0

    /** 窑高下限：低于此值不构成竖向煅烧空间。 */
    const val MIN_HEIGHT_M: Double = 0.1

    /** 窑高上限：超过此值视为超高层窑，落料与通风均超出经验区间。 */
    const val MAX_HEIGHT_M: Double = 60.0

    /** 装料量下限：零料即为空窑，不出灰。 */
    const val MIN_CHARGE_TONS: Double = 0.0

    /** 装料量上限：超过此值视为超载，炉温与透气性无法保证。 */
    const val MAX_CHARGE_TONS: Double = 500.0

    /** 单位容积耗燃料折比：吨燃料每立方米窑容，随窑容同步放大。 */
    const val FUEL_PER_CUBIC_M: Double = 0.12

    /** 点火段燃料占总燃料比例：起燃阶段需要额外火力焙透窑体。 */
    const val FUEL_IGNITION_SHARE: Double = 0.35

    /** 石灰石烧成石灰的出灰率：碳酸盐分解脱水脱碳后的质量折比。 */
    const val YIELD_RATIO: Double = 0.58

    /** 杂质灰渣占装料比：剥离的泥土、燧石与未烧透心料折量。 */
    const val SLAG_RATIO: Double = 0.07

    /** 合理装料密度下限：吨每立方米，低于此值说明窑容闲置。 */
    const val IDEAL_DENSITY_LOW: Double = 0.6

    /** 合理装料密度上限：吨每立方米，高于此值说明透气性受压。 */
    const val IDEAL_DENSITY_HIGH: Double = 1.4

    /** 单层石料码放折算高度：米，用于由窑高估算层数。 */
    const val STONE_LAYER_HEIGHT_M: Double = 0.3

    /** 料层通风孔隙率：烟气可通行的截面占底截面比例。 */
    const val AIR_POROSITY: Double = 0.35

    /** 单窑周期基准小时：不含窑高附加的起底耗时。 */
    const val CYCLE_BASE_HOURS: Double = 12.0

    /** 每米窑高附加煅烧小时：窑越高，热量贯通料层所需时间越长。 */
    const val CYCLE_HOUR_PER_M: Double = 0.8

    /** 全年可生产小时口径：扣除检修与停火后的折算工时。 */
    const val ANNUAL_AVAILABLE_HOURS: Double = 7200.0

    /** 杂煤折标煤系数：本地燃料换算为标准煤的经验折比。 */
    const val COAL_EQUIVALENT: Double = 0.9

    /** 石料松方密度：吨每立方米，松散堆积状态下的石料折算质量。 */
    const val STONE_BULK_DENSITY: Double = 1.6
}
