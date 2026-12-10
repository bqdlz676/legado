package io.legado.app.core.host.granaryblank

/**
 * 仓廪空态兜底模型：针对空尺寸、零刃角、负尺寸、全 NaN、极巨、极微六种失实输入，
 * 各返回确定对象；全程不返回 null、不抛异常。
 * 设计取向：能修则修（夹回量程），不能修则落零值占位，并在结果里留痕原输入。
 */

/** 六种空态类别加正常态；fallbackCode 与类别一一对应，便于统计落账。 */
enum class GranaryBlankKind(
    val fallbackCode: Int,
    val label: String
) {

    /** 正常输入，无需兜底。 */
    NORMAL(0, "正常"),

    /** 空尺寸：长宽皆为 0，器形缺失。 */
    EMPTY_SIZE(1, "空尺寸"),

    /** 零刃角：刃角为 0，楔角不成形。 */
    ZERO_ANGLE(2, "零刃角"),

    /** 负尺寸：长宽任一为负，几何不可成立。 */
    NEGATIVE_SIZE(3, "负尺寸"),

    /** 全 NaN：三项任一非有限值，数据整体脱失。 */
    ALL_NAN(4, "参数非有限"),

    /** 极巨：任一值越过极巨阈值，下料失实。 */
    HUGE(5, "极巨"),

    /** 极微：任一正值小于极微阈值，加工残件。 */
    TINY(6, "极微");
}

/** 兜底量程常量：修复时夹回的边界，与犁具量程口径保持一致。 */
object GranaryBlankRange {

    /** 毫米尺寸下限。 */
    const val MIN_MM = 1.0

    /** 毫米尺寸上限。 */
    const val MAX_MM = 10000.0

    /** 刃角下限（度）。 */
    const val MIN_ANGLE_DEG = 1.0

    /** 刃角上限（度）。 */
    const val MAX_ANGLE_DEG = 90.0

    /** 极巨阈值：超过即按极巨处理。 */
    const val HUGE_THRESHOLD = 1.0e12

    /** 极微阈值：正数值小于即按极微处理。 */
    const val TINY_THRESHOLD = 1.0e-9

    /** 修复用默认刃长（毫米）。 */
    const val DEFAULT_LENGTH = 300.0

    /** 修复用默认刃宽（毫米）。 */
    const val DEFAULT_WIDTH = 40.0

    /** 修复用默认刃角（度）。 */
    const val DEFAULT_ANGLE = 25.0
}

/** 空态入参：长宽与刃角，允许传入 NaN、0、负值、极端值，由主持者分流。 */
data class GranaryBlankInput(
    val lengthMm: Double,
    val widthMm: Double,
    val edgeAngleDeg: Double
)

/**
 * 兜底结果：原输入留痕于 original* 字段，修复后取值在 repaired* 字段；
 * safe* 三项为可直接陈列的成算占位值。repaired 标记本次是否做过修复。
 */
data class GranaryBlankResult(
    val kind: GranaryBlankKind,
    val originalLengthMm: Double,
    val originalWidthMm: Double,
    val originalAngleDeg: Double,
    val repairedLengthMm: Double,
    val repairedWidthMm: Double,
    val repairedAngleDeg: Double,
    val safeDepthMm: Double,
    val safeResistance: Double,
    val safeWear: Double,
    val repaired: Boolean,
    val note: String
)

/** 一批空态记录的汇总口径。 */
data class GranaryBlankSummary(
    val total: Int,
    val normal: Int,
    val repaired: Int,
    val unrepaired: Int,
    val byKind: Map<GranaryBlankKind, Int>
)
