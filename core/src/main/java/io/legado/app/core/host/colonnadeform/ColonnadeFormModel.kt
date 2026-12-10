package io.legado.app.core.host.colonnadeform

/**
 * 廊院形制注记模型：输入柱距、开间数、台基高，折算通长、柱网比与台阶步数。
 * 本包只做建筑形制口径的纯几何折算，不触碰界面、存储与平台 API。
 */

/** 校验结论码：越界与非法入参一律走错误码，由宿主方法判码返回，不向调用方抛异常 */
enum class FormCode {
    /** 全部入参落在合法区间内，折算数值可被采信 */
    OK,
    /** 柱距为空、非数、非有限或落在廊庑尺度区间之外 */
    ERR_SPACING,
    /** 开间数不是正整数或超出跨间上限 */
    ERR_BAYS,
    /** 台基高为负或超出台基高度上限 */
    ERR_HEIGHT,
    /** 至少一个浮点入参是 NaN 或无穷大，无法参与几何折算 */
    ERR_NAN_INPUT
}

/** 柱距下限（米）：低于此值视为残损数据，古建单跨不会缩到十厘米以内 */
const val MIN_SPACING = 0.1
/** 柱距上限（米）：超过此值已非廊庑尺度，按越界处理 */
const val MAX_SPACING = 20.0
/** 开间数下限：廊庑至少一跨，无跨间即不成形制 */
const val MIN_BAYS = 1
/** 开间数上限：兜底巨型排屋，防止柱距与跨间连乘出天文数字 */
const val MAX_BAYS = 1000
/** 台基高下限（米）：允许平地起基，但不允许负高 */
const val MIN_HEIGHT = 0.0
/** 台基高上限（米）：超过此值视为城台而非建筑台基 */
const val MAX_HEIGHT = 30.0
/** 每步常规踏跺高度（米）：宋清式阶高约一尺上下，取十五厘米为折步基准 */
const val STEP_RISE = 0.15

/** 柱网比疏档上限：低于该密度视为疏朗柱网 */
const val RATIO_SPARSE = 0.25
/** 柱网比密档下限：高于该密度视为密集柱网 */
const val RATIO_DENSE = 1.0

/**
 * 形制输入三元组。
 * @param baySpacing 柱距（米），相邻两柱中到中的水平距离
 * @param bayCount 开间数，即横向跨间数量
 * @param platformHeight 台基高（米），由地面至阶条石上皮的垂直高度
 */
data class FormInput(
    val baySpacing: Double,
    val bayCount: Int,
    val platformHeight: Double
)

/**
 * 形制折算结果。非法入参时数值字段回零，由 [code] 标明原因，调用方判码取值。
 * @param totalLength 通长（米），首柱中至末柱中，等于柱距乘开间数
 * @param bayCount 开间数原值，供批次反推柱头数量使用
 * @param gridRatio 柱网比，单位长度内的跨间密度，等于开间数除以柱距
 * @param stepCount 台阶步数，台基高按常规阶高向上取整
 * @param code 校验结论码
 * @param message 人读说明，标注命中的边界与兜底口径
 */
data class FormResult(
    val totalLength: Double,
    val bayCount: Int,
    val gridRatio: Double,
    val stepCount: Int,
    val code: FormCode,
    val message: String
)

/** 长度分档条目：按通长归入短、中、长三档，供批次分布统计使用 */
enum class LengthBand(val label: String) {
    /** 短廊：通长不足十米 */
    SHORT("短廊"),
    /** 中廊：通长十至三十米 */
    MID("中廊"),
    /** 长廊：通长三十米以上 */
    LONG("长廊")
}

/** 步数分档条目：按台阶步数归入无阶、单阶、多阶三档 */
enum class StepBand(val label: String) {
    /** 无阶：台基平地，不出踏步 */
    NO_STEP("无阶"),
    /** 单阶：踏步一至两步 */
    FEW_STEP("单阶"),
    /** 多阶：踏步三步及以上 */
    MANY_STEP("多阶")
}

/** 柱网密度分档：与柱网比阈值对应，供批次密度分布统计 */
enum class DensityBand(val label: String) {
    /** 疏朗：跨间密度低 */
    SPARSE("疏朗"),
    /** 适中：跨间密度居中 */
    MID("适中"),
    /** 密集：跨间密度高 */
    DENSE("密集")
}

/** 错误分布条目：按结论码分组计数 */
data class FormCountBreakdown(val code: FormCode, val count: Int)

/** 长度分档分布条目：记录某一档内的形制条目数量 */
data class FormLengthBandCount(val band: LengthBand, val count: Int)

/** 步数分档分布条目：记录某一档内的踏步条目数量 */
data class FormStepBandCount(val band: StepBand, val count: Int)

/** 密度分档分布条目：记录某一档内的柱网条目数量 */
data class FormDensityBandCount(val band: DensityBand, val count: Int)

/**
 * 字段诊断条目：定位到具体入参字段，说明越界原因与对应错误码。
 * @param field 入参字段名
 * @param issue 人读越界原因
 * @param code 对应结论码
 */
data class FormDiagnosis(val field: String, val issue: String, val code: FormCode)

/**
 * 合法建议条目：把越界字段夹持到最近边界，供注记展示参考；不回写原始结果。
 * @param suggestSpacing 建议柱距（米）
 * @param suggestBays 建议开间数
 * @param suggestHeight 建议台基高（米）
 * @param adjusted 是否有字段被夹持调整
 */
data class FormAdvice(
    val suggestSpacing: Double,
    val suggestBays: Int,
    val suggestHeight: Double,
    val adjusted: Boolean
)

/**
 * 取值区间描述条目：供界面或文档核对每个入参的合法范围与单位。
 * @param label 字段中文名
 * @param lower 下界
 * @param upper 上界
 * @param unit 计量单位
 */
data class FormRange(val label: String, val lower: Double, val upper: Double, val unit: String)
