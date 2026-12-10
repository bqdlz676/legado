package io.legado.app.core.host.claystampblank

/**
 * 六种兜底场景域模型：空俑体、零肩宽、负泥料量、全 NaN、极巨、极微。
 * 为什么单独成层：兜底口径必须可枚举、可统计，集中在 Model 写死六种场景键，
 * Host 负责把脏输入收敛为确定对象，Stats 负责场景计数。
 * 适用条件：兜底只给安全默认值与钳制值，不做工艺推算；禁止 null、禁止抛异常。
 */

/** 与形制包对齐的合法区间；本包只做钳制与回落，不重复工艺系数。 */
object BlankBounds {
    const val HEIGHT_MIN = 3.0
    const val HEIGHT_MAX = 200.0
    const val SHOULDER_MIN = 1.0
    const val SHOULDER_MAX = 120.0
    const val CLAY_MIN = 0.1
    const val CLAY_MAX = 500.0

    // 缺省坯件规格：取常规小俑尺寸，保证兜底对象可直接进入后续注记流程。
    const val DEFAULT_HEIGHT = 20.0
    const val DEFAULT_SHOULDER = 6.0
    const val DEFAULT_CLAY = 2.0
}

/** 场景错误码：400 为合法直通，401–406 对应六种兜底。 */
object BlankCode {
    const val OK_SAFE = 400
    const val BLANK_EMPTY = 401
    const val BLANK_ZERO_SHOULDER = 402
    const val BLANK_NEG_CLAY = 403
    const val BLANK_ALL_NAN = 404
    const val BLANK_OVERSIZE = 405
    const val BLANK_UNDERSIZE = 406
}

/** 六种兜底场景枚举：键值与错误码一一对应，便于统计时按场景归集。 */
enum class BlankCase(val code: Int, val label: String, val reason: String) {
    EMPTY_BODY(BlankCode.BLANK_EMPTY, "空俑体", "俑高缺失或为零，回落缺省坯高"),
    ZERO_SHOULDER(BlankCode.BLANK_ZERO_SHOULDER, "零肩宽", "肩宽为零，回落缺省肩宽"),
    NEG_CLAY(BlankCode.BLANK_NEG_CLAY, "负泥料量", "泥料量为负，钳制到泥料下限"),
    ALL_NAN(BlankCode.BLANK_ALL_NAN, "参数全 NaN", "三项参数均非有限，整体回落缺省规格"),
    OVERSIZE(BlankCode.BLANK_OVERSIZE, "极巨超限", "参数超出上限，钳制到上限"),
    UNDERSIZE(BlankCode.BLANK_UNDERSIZE, "极微不足", "参数低于下限，钳制到下限");
}

/** 兜底结果：三项规格为确定数值，clamped 标记是否经过钳制，filled 标记是否补过缺省值。 */
data class BlankResult(
    val errorCode: Int,
    val caseLabel: String,
    val heightCm: Double,
    val shoulderCm: Double,
    val clayKg: Double,
    val clamped: Boolean,
    val filled: Boolean,
    val reason: String
)

/** 缺省规格说明：固定一句话备注，全 NaN 与缺字段场景共用，保证文案口径一致。 */
const val DEFAULT_SPEC_NOTE = "缺省小俑规格：高20cm·肩宽6cm·泥料2kg"

/** 兜底结果快照，供 Stats 按场景归集计数。 */
data class BlankSnapshot(val result: BlankResult)
