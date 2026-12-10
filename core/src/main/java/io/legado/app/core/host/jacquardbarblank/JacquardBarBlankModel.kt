package io.legado.app.core.host.jacquardbarblank

// 六种兜底层：承载原始花板、兜底分类、清洗安全值与钳制痕迹，保证任何脏输入都落到确定对象。

/**
 * 兜底分类：六种异常输入加一类正常。
 * 顺序即判定优先级：非有限值最先拦截，再查超限、负值、空白、零孔、极微。
 */
enum class BlankCase(
    val code: String,
    val label: String,
    val fallbackCode: Int
) {
    EMPTY("empty", "空花板", 1),
    ZERO_HOLES("zero_holes", "零孔数", 2),
    NEG_THICKNESS("neg_thickness", "负板厚", 3),
    ALL_NAN("all_nan", "参数全 NaN", 4),
    OVERSIZE("oversize", "极巨超限", 5),
    TINY("tiny", "极微低于下限", 6),
    NORMAL("normal", "参数正常", 0)
}

/** 原始花板入参：孔数、板长、板厚；允许携带 NaN、负值与极值，由宿主清洗。 */
data class RawBoard(
    val holes: Int,
    val length: Double,
    val thickness: Double
)

/**
 * 兜底结果：分类代码、分类名、清洗后的安全孔数/板长/板厚、距上下限距离、
 * 被钳制字段、错误码与备注。任何分支都返回本对象，禁止 null、禁止抛异常。
 */
data class BlankResult(
    val caseCode: String,
    val caseLabel: String,
    val safeHoles: Int,
    val safeLength: Double,
    val safeThickness: Double,
    val lengthMargin: Double,
    val thicknessMargin: Double,
    val clampedFields: String,
    val errorCode: Int,
    val note: String
)

/** 被钳制字段标记：用于汇总层统计哪一类脏值最多。 */
object ClampField {
    const val HOLES = "holes"
    const val LENGTH = "length"
    const val THICKNESS = "thickness"
    const val NONE = "none"
}

/**
 * 兜底边界常量。
 * 与形制包同一组上下限口径，避免同一份输入在两包被判成不同极端。
 */
object BlankLimits {
    /** 孔数上限。 */
    const val MAX_HOLES = 10000
    /** 板长上限（寸）。 */
    const val MAX_LENGTH = 5000.0
    /** 板厚上限（分）。 */
    const val MAX_THICKNESS = 100.0
    /** 板长下限（寸）。 */
    const val MIN_LENGTH = 1.0
    /** 板厚下限（分）。 */
    const val MIN_THICKNESS = 0.1
    /** NaN 兜底板长（寸）。 */
    const val DEFAULT_LENGTH = 100.0
    /** NaN 兜底板厚（分）。 */
    const val DEFAULT_THICKNESS = 5.0
}
