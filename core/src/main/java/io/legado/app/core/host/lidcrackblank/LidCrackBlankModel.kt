package io.legado.app.core.host.lidcrackblank

/**
 * 印泥盒六种兜底注记——模型层。
 * 职责：钉死六种异常入参对应的兜底对象形状与类别码。
 * 适用条件：任何上游喂进空身、零径、负深、全 NaN、极巨、极微输入时，都必须拿到
 * 一个确定对象，不允许返回 null、不允许抛异常；派生量给安全缺省，不参与真实工艺判定。
 */

/** 哨兵类别：参数可走正常流程，不属于六类兜底之一。 */
const val BLANK_CLEAN = 0
/** 兜底类别：空盒身，三路尺寸全缺。 */
const val BLANK_EMPTY_BODY = 1
/** 兜底类别：零盒径，口径为 0。 */
const val BLANK_ZERO_DIAMETER = 2
/** 兜底类别：负盒深，深度为负。 */
const val BLANK_NEG_DEPTH = 3
/** 兜底类别：参数全 NaN，三路尺寸都是非数值。 */
const val BLANK_ALL_NAN = 4
/** 兜底类别：极巨，尺寸超工艺上限。 */
const val BLANK_TOO_HUGE = 5
/** 兜底类别：极微，尺寸低于工艺下限。 */
const val BLANK_TOO_TINY = 6

/** 工艺参考下限（毫米）：用于极微类对照，本包只留档不做真实核算。 */
const val REFERENCE_MIN_MM = 20.0
/** 工艺参考上限（毫米）：用于极巨类对照。 */
const val REFERENCE_MAX_MM = 200.0

/**
 * 兜底结果对象。
 *
 * @property kind 兜底类别码，见本包 BLANK_* 常数
 * @property diameterMm 兜底留存的盒径
 * @property depthMm 兜底留存的盒深
 * @property lidDiameterMm 兜底留存的盖径
 * @property capacityMl 兜底容泥量，恒为安全缺省 0
 * @property rimWidthMm 兜底密封面宽，恒为安全缺省 0
 * @property stamps 兜底可钤次数，恒为 0
 * @property note 人话判语，说明命中哪一类兜底
 */
data class LidCrackBlankModel(
    val kind: Int,
    val diameterMm: Double,
    val depthMm: Double,
    val lidDiameterMm: Double,
    val capacityMl: Double,
    val rimWidthMm: Double,
    val stamps: Long,
    val note: String,
)

/**
 * 六类兜底的人话说明表。
 * 为什么单独成表：类别码在工厂方法、统计摘要、台账文案三处复用，集中一处避免文案分叉。
 */
val FALLBACK_DESCRIPTIONS: Map<Int, String> = mapOf(
    BLANK_EMPTY_BODY to "盒身信息全缺，按空样留档",
    BLANK_ZERO_DIAMETER to "口径为零，内腔无容积",
    BLANK_NEG_DEPTH to "深度为负，物理上不成立",
    BLANK_ALL_NAN to "三路尺寸均为非数值，未参与运算",
    BLANK_TOO_HUGE to "尺寸远超工艺上限",
    BLANK_TOO_TINY to "尺寸低于工艺下限",
)

/** 兜底类别总数，定长数组与遍历都以此为界。 */
const val FALLBACK_KIND_COUNT = 6

/** 正常档内哨兵类别的说明文案，与 sanitize 出口一致。 */
const val CLEAN_NOTE = "参数在工艺档内，转正常形制流程"

/** 兜底派生量的统一说明：六类兜底不反推体积与次数，派生量恒为安全缺省。 */
const val FALLBACK_DERIVED_NOTE = "兜底样不参与形制运算，派生量取安全缺省"

/** 兜底台账版本标记，随说明文案一并留档，便于后续口径追溯。 */
const val BLANK_LEDGER_VERSION = "v1"

/** 兜底分组标签，台账归类时与其他工艺注记包区分。 */
const val FALLBACK_TAG = "inkpaste-blank"

/** 三路尺寸字段名，台账铺列时按此顺序出列，与模型字段一一对应。 */
val DIMENSION_LABELS: List<String> = listOf("盒径", "盒深", "盖径")

/** 六类兜底类别码按序排列，遍历分派与台账铺底统一用这张表。 */
val FALLBACK_KINDS: List<Int> = listOf(
    BLANK_EMPTY_BODY,
    BLANK_ZERO_DIAMETER,
    BLANK_NEG_DEPTH,
    BLANK_ALL_NAN,
    BLANK_TOO_HUGE,
    BLANK_TOO_TINY,
)
