package io.legado.app.core.host.fringeblank

/**
 * fringeblank 包：六种输入兜底。
 * 空机幅、零经密、负绒高、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种异常输入各返回确定对象：字段类型固定、数值有限、消息明确，
 * 禁止 null、禁止抛异常。本包是上游所有异常口径的最后一道防线。
 */

/** 兜底类别常量：与六种异常输入一一对应。 */
object FringeBlankKind {
    /** 空机幅：幅宽为零。 */
    const val EMPTY_WIDTH = 1
    /** 零经密：经线密度为零。 */
    const val ZERO_DENSITY = 2
    /** 负绒高：绒高为负。 */
    const val NEGATIVE_HEIGHT = 3
    /** 参数全 NaN：三项输入均为非数值。 */
    const val ALL_NAN = 4
    /** 极巨：任一参数超出上限。 */
    const val OVERSIZE = 5
    /** 极微：任一参数低于下限。 */
    const val UNDERSIZE = 6
}

/** 严重度常量：供上游按轻重分流复核，1 轻微、2 严重。 */
object FringeBlankSeverity {
    /** 轻微：单项零值或临界越界，归一后可直接使用。 */
    const val LIGHT = 1
    /** 严重：全 NaN 或负值，原值不可用，整体按默认口径重建。 */
    const val SEVERE = 2
}

/** 兜底输入：kindHint 指明异常类别，三项原值供归一化时参考与回写。 */
data class FringeBlankInput(
    val kindHint: Int,
    val widthM: Double,
    val pileHeightMm: Double,
    val warpDensityPerM: Double
)

/**
 * 兜底结果。
 * kind：命中的异常类别，取值见 [FringeBlankKind]。
 * normalizedWidthM / normalizedHeightMm / normalizedDensityPerM：归一化后的有限安全值。
 * originalWidthM / originalHeightMm / originalDensityPerM：原值回写，便于审计追溯。
 * severity：严重度，取值见 [FringeBlankSeverity]。
 * recoverySteps：逐项处置说明，记录每个字段采用的口径。
 * fallbackCode：0 已恢复为安全值；1 无法恢复（本包六种口径均恢复，保留该码供扩展）。
 * message：兜底说明，写明原值问题与采用的安全口径。
 */
data class FringeBlankResult(
    val kind: Int,
    val normalizedWidthM: Double,
    val normalizedHeightMm: Double,
    val normalizedDensityPerM: Double,
    val originalWidthM: Double,
    val originalHeightMm: Double,
    val originalDensityPerM: Double,
    val severity: Int,
    val recoverySteps: List<String>,
    val fallbackCode: Int,
    val message: String
)

/** 兜底处置码：与 Host、测试同一口径。 */
object FringeBlankCode {
    /** 已恢复：异常值被替换为默认值或钳制到边界内。 */
    const val RECOVERED = 0
    /** 未恢复：保留位，当前六种口径不会返回。 */
    const val REJECTED = 1
}

/** 安全口径常量：默认值、上下限集中存放，六种兜底共用同一套边界。 */
object FringeBlankSpec {
    /** 默认幅宽：米，空幅与 NaN 时采用。 */
    const val DEFAULT_WIDTH_M = 1.2

    /** 默认绒高：毫米，负绒高与 NaN 时采用。 */
    const val DEFAULT_HEIGHT_MM = 10.0

    /** 默认经密：根/米，零经密与 NaN 时采用。 */
    const val DEFAULT_DENSITY_PER_M = 400.0

    /** 幅宽上限：米。 */
    const val MAX_WIDTH_M = 10.0

    /** 绒高上限：毫米。 */
    const val MAX_HEIGHT_MM = 50.0

    /** 经密上限：根/米。 */
    const val MAX_DENSITY_PER_M = 2000.0

    /** 幅宽下限：米，低于视为极微。 */
    const val MIN_WIDTH_M = 0.01

    /** 绒高下限：毫米。 */
    const val MIN_HEIGHT_MM = 0.1

    /** 经密下限：根/米。 */
    const val MIN_DENSITY_PER_M = 1.0
}

/**
 * 批量归集：六类兜底各自计数、占比与恢复情况。
 * kindCounts 顺序固定为六类；kindPercentages 为各类占总量比例。
 * recoveryRate：恢复条数除以总条数，空批为 0，不除零。
 */
data class FringeBlankTally(
    val totalCount: Int,
    val recoveredCount: Int,
    val rejectedCount: Int,
    val recoveryRate: Double,
    val kindCounts: List<Int>,
    val kindPercentages: List<Double>
)
