package io.legado.app.core.host.armorform

/**
 * armorform 包的数据契约：甲片叠压几何的入参、派生量、失败对象与统计板。
 * 口径只做武备注记统计，不涉任何现实用途；派生量都在 Host 内算好，Model 只做载体。
 */

/** 入参越界时返回的错误码；按口径约定不抛异常，由 Host 转成确定的失败对象。 */
enum class ArmorFormErrorCode {
    /** 任一入参为 NaN：NaN 不参与算术，先挡在最外层，避免污染后续比值与排序。 */
    E_NAN_INPUT,

    /** 尺寸或叠量为负：几何量不允许为负，负值视作录入错误，不做自动取正。 */
    E_NEGATIVE,

    /** 片长或片宽为零：分母为零会让覆盖率与活动度退化，直接判无效而非给无穷大。 */
    E_ZERO_DIM,

    /** 叠量不小于片长：露出长度非正，叠压已丧失铺装意义，判越界。 */
    E_OVERFLOW,

    /** 数值超出记记阈值：极巨或极微会让浮点比值失稳，按无效处理，不在此处截断。 */
    E_EXTREME
}

/** 原始甲片几何入参；只做数据载体，不做校验，校验职责归 Host。 */
data class RawScales(
    val length: Double,
    val width: Double,
    val thickness: Double,
    val overlap: Double
)

/** 成功结果：几何派生量分组挂出，覆盖率/活动度/等效厚度为主口径，其余为辅助备查量。 */
data class ArmorFormOutcome(
    /** 覆盖率：叠压后单片露出面积占名义面积之比，落在 (0,1]。 */
    val coverage: Double,

    /** 活动度：叠量占片长比例的补数，叠量越小活动余量越大，落在 (0,1]。 */
    val mobility: Double,

    /** 等效厚度：搭接段尾片叠加在本片之上，按叠量占比加权折算的厚度，单位与入参一致。 */
    val eqThickness: Double,

    /** 名义面积：片长乘片宽，未扣叠压的整片面积，用于面积类比值的分母。 */
    val nominalArea: Double,

    /** 露出面积：宽乘露出长度，扣掉被邻片压住部分后的净面积。 */
    val exposedArea: Double,

    /** 搭接率：叠量占片长之比，与活动度互补，用于衡量叠压密实程度。 */
    val overlapRatio: Double,

    /** 刚柔指数：厚度比片长，值越大越偏硬挺，仅作记记排序参考，不代表现实性能。 */
    val stiffness: Double,

    /** 长宽比：片长比片宽，用于识别狭长片与方片两类铺排形态。 */
    val aspect: Double
)

/** 失败结果：携带错误码与原始入参快照，便于上层留痕而不吞掉现场。 */
data class ArmorFormFailure(
    val code: ArmorFormErrorCode,
    val raw: RawScales
)

/** 统一返回闭包：成功挂派生量，失败挂错误码；上层用 sealed 分支判定，不判 null。 */
sealed interface ArmorFormResult {
    data class Ok(val outcome: ArmorFormOutcome) : ArmorFormResult
    data class Fail(val failure: ArmorFormFailure) : ArmorFormResult
}

/** 覆盖率分档：按露出占比把单片归入高/中/低三档，仅用于批次聚合展示。 */
enum class CoverageBand {
    /** 覆盖率 ≥ 0.8：露出充分，叠压浅。 */
    HIGH,

    /** 覆盖率 [0.5,0.8)：中等叠压。 */
    MID,

    /** 覆盖率 < 0.5：叠压深，露出受限。 */
    LOW
}

/** 刚柔分档：按刚柔指数把单片归入软/中/刚三档，阈值写死，仅用于批次聚合展示。 */
enum class Rigidity {
    /** 刚柔指数 < 0.02：偏软，活动余量足。 */
    SOFT,

    /** 刚柔指数 [0.02,0.08)：中等挺度。 */
    MID,

    /** 刚柔指数 ≥ 0.08：偏硬挺。 */
    STIFF
}

/** 批次统计板：汇总成功派生量的均值/极值、失败码分布与分档计数；纯数据，无副作用。 */
data class ArmorFormStatsBoard(
    val total: Int,
    val okCount: Int,
    val failCount: Int,
    val avgCoverage: Double,
    val avgMobility: Double,
    val avgEqThickness: Double,
    val minCoverage: Double,
    val maxCoverage: Double,
    val minMobility: Double,
    val maxMobility: Double,
    val failByCode: Map<ArmorFormErrorCode, Int>,
    val bandByCoverage: Map<CoverageBand, Int>,
    val rigidityByKind: Map<Rigidity, Int>
)
