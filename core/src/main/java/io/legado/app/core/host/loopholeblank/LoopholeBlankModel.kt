package io.legado.app.core.host.loopholeblank

/**
 * 六种兜底（loopholeblank）数据模型。
 * 口径：空铺首、零环径、负兽面径、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种输入各返回确定对象；禁止 null、禁止抛异常，非法值一律夹回合法区间。
 */

// 六种兜底类别编码：与工艺台账的异常类型一一对应。
const val CASE_EMPTY = "EMPTY"          // 空铺首：标识与数值缺省
const val CASE_ZERO_RING = "ZERO_RING"  // 零环径：环圈未给尺寸
const val CASE_NEG_FACE = "NEG_FACE"    // 负兽面径：尺寸录反方向
const val CASE_ALL_NAN = "ALL_NAN"      // 参数全 NaN：仪表/解析缺失
const val CASE_HUGE = "HUGE"            // 极巨：任一径超上限
const val CASE_TINY = "TINY"             // 极微：任一径低于下限

// 合法区间（毫米）：与形制包口径一致，兜底夹回不得越出此界。
const val BLANK_FACE_MIN = 20.0
const val BLANK_FACE_MAX = 400.0
const val BLANK_RING_MIN = 30.0
const val BLANK_RING_MAX = 500.0
const val BLANK_BAR_MIN = 3.0
const val BLANK_BAR_MAX = 60.0

// 标准样件兜底值：缺省无依据时按常规中小号铺首给出，保证下游有确定尺寸可渲染。
const val FACE_DEFAULT = 120.0
const val RING_DEFAULT = 140.0
const val BAR_DEFAULT = 12.0

/** 兜底请求：类别码加三径；调用方按异常来源选类别码。 */
data class LoopholeBlankRequest(
    val caseCode: String,
    val faceDia: Double,
    val ringDia: Double,
    val barDia: Double
)

/**
 * 兜底结果。recovered 表示是否在登记类别内完成夹回；
 * fallback 为夹回后的确定三径（兽面, 环, 截面）；reason 说明处置依据，note 留档。
 */
data class LoopholeBlankOutcome(
    val caseCode: String,
    val recovered: Boolean,
    val fallback: Triple<Double, Double, Double>,
    val reason: String,
    val note: String
)
