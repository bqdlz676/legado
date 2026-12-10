package io.legado.app.core.host.stairflightblank

/**
 * 空态兜底模型：空柱距、零开间、负台基高、参数全 NaN、极巨、极微六类输入，
 * 每类都返回确定对象；全程禁止 null、禁止抛异常。
 */

/** 兜底默认柱距（米）：取常规廊庑三跨距，供空值与非法值回退 */
const val DEFAULT_SPACING = 3.0
/** 兜底默认开间数：两跨起步，保证形制成立 */
const val DEFAULT_BAYS = 2
/** 兜底默认台基高（米）：低矮台明 */
const val DEFAULT_HEIGHT = 0.3

/** 合法柱距下限（米）：极微值夹持到此下限 */
const val MIN_SPACING = 0.1
/** 合法柱距上限（米）：极巨值夹持到此上限 */
const val MAX_SPACING = 20.0
/** 合法开间下限：零与负值夹持到此下限 */
const val MIN_BAYS = 1
/** 合法开间上限：极巨开间夹持到此上限 */
const val MAX_BAYS = 1000
/** 合法台基高下限（米）：负高夹持到零 */
const val MIN_HEIGHT = 0.0
/** 合法台基高上限（米）：极巨高度夹持到此上限 */
const val MAX_HEIGHT = 30.0

/** 极巨样本柱距（米）：远超廊庑尺度，用于验证夹持链路 */
const val HUGE_SPACING = 1e12
/** 极巨样本开间数：远超跨间上限 */
const val HUGE_BAYS = 100000
/** 极巨样本台基高（米）：远超台基上限 */
const val HUGE_HEIGHT = 1e9
/** 极微样本柱距（米）：接近浮点最小正值 */
const val TINY_SPACING = 1e-12
/** 极微样本台基高（米）：接近浮点最小正值 */
const val TINY_HEIGHT = 1e-12

/** 六类空态与非法输入场景，逐一对应一条兜底链路 */
enum class BlankCase(val label: String) {
    /** 空柱距：柱距缺失或为零 */
    EMPTY_SPACING("空柱距"),
    /** 零开间：跨间数为零，不成形制 */
    ZERO_BAYS("零开间"),
    /** 负台基高：高度为负，非标准层级 */
    NEGATIVE_HEIGHT("负台基高"),
    /** 参数全 NaN：三个浮点入参均非数 */
    ALL_NAN("参数全 NaN"),
    /** 极巨：数值远超合法上限 */
    HUGE("极巨"),
    /** 极微：数值接近浮点最小正值 */
    TINY("极微")
}

/** 兜底结论码：正常回退默认、非法值回退默认、越界值夹持到边界 */
enum class BlankCode {
    /** 取默认值复原形制 */
    RESOLVED,
    /** 非法或缺失值回退默认参数 */
    FALLBACK,
    /** 越界值夹持到合法上下界，保留原值方向 */
    GUARD_CLAMP
}

/**
 * 兜底结果对象。
 * @param spacing 清洗后的柱距（米）
 * @param bays 清洗后的开间数
 * @param height 清洗后的台基高（米）
 * @param resolved 是否复原为可参与后续折算的合法参数
 * @param code 兜底结论码
 * @param note 人读说明，标注命中场景与清洗口径
 */
data class BlankFallback(
    val spacing: Double,
    val bays: Int,
    val height: Double,
    val resolved: Boolean,
    val code: BlankCode,
    val note: String
)

/** 空态覆盖条目：记录某一场景是否已给出兜底对象 */
data class BlankCaseCoverage(val case: BlankCase, val covered: Boolean)

/**
 * 兜底报告条目：保留原始样本值与清洗后结果，供排查链路回溯。
 * @param case 命中场景
 * @param rawSpacing 原始柱距（米）
 * @param rawBays 原始开间数
 * @param rawHeight 原始台基高（米）
 * @param fallback 清洗后兜底对象
 */
data class GuardReport(
    val case: BlankCase,
    val rawSpacing: Double,
    val rawBays: Int,
    val rawHeight: Double,
    val fallback: BlankFallback
)

/**
 * 结论码分布条目：记录某一结论码下的条目数量。
 * @param code 结论码
 * @param count 条目数
 */
data class BlankCodeCount(val code: BlankCode, val count: Int)
