package io.legado.app.core.host.toeboxblank

/**
 * 六种兜底模块（toeboxblank）：对空鞋楦、零脚长、负脚宽、全 NaN、极巨、极微六类坏输入给出确定对象。
 * 为什么兜底单列一包：坏输入在别的模块里是拒收对象，本包负责把坏输入折算成可用默认值，避免空白态与崩溃。
 * 适用条件：任何入参组合都必须返回非空结果；禁止 null 字段、禁止抛异常。
 */

/**
 * 兜底情形枚举：前六项对应规格六类坏输入，OK 为正常记录。
 * 为什么带 code：工艺单与统计按码留痕，不依赖文案匹配。
 */
enum class BlankCase(val code: String, val label: String) {
    /** 空鞋楦：整条量体记录缺失，连默认参照都未带入。 */
    EMPTY_LAST("B1", "空鞋楦"),

    /** 零脚长：长度记录为 0，无法成楦。 */
    ZERO_LENGTH("B2", "零脚长"),

    /** 负脚宽：宽度记录为负，量体方向反了。 */
    NEG_WIDTH("B3", "负脚宽"),

    /** 参数全 NaN：三项均为非数，几何换算无意义。 */
    ALL_NAN("B4", "全 NaN"),

    /** 极巨：任一标量超过上限，按超大号误记兜底。 */
    HUGE("B5", "极巨超限"),

    /** 极微：任一标量低于下限，按超小号误记兜底。 */
    TINY("B6", "极微不足"),

    /** 正常记录：三项均在合法区间内。 */
    OK("B0", "正常")
}

/**
 * 兜底结果记录：标量恒为合法默认值或原值，repaired 标记是否被修复过。
 * 为什么不允许 null：下游排版与排料读到结果即可用，判空责任不上推。
 */
data class BlankResult(
    val case: BlankCase,
    val repaired: Boolean,
    val lengthMm: Double,
    val widthMm: Double,
    val girthMm: Double,
    val reason: String
)

/**
 * 单字段修复记录：字段名、原值、兜底值与是否被替换。
 * 为什么按字段留痕：整体兜底结果只说修过，字段记录能定位坏在哪一项。
 */
data class FieldRepair(
    val field: String,
    val raw: Double,
    val fallback: Double,
    val repaired: Boolean
)

/** 兜底默认值：取常规成人中间码，修复后可直接进入后续工艺估算。 */
object ToeboxblankDefaults {
    /** 默认脚长 250mm，对应常见女码中段。 */
    const val LENGTH_MM = 250.0

    /** 默认脚宽 95mm，对应常规跖宽。 */
    const val WIDTH_MM = 95.0

    /** 默认楦围 250mm，对应常规跖围。 */
    const val GIRTH_MM = 250.0
}

/** 合法区间常量：与形制包口径一致，兜底值必须落在此区间内。 */
object ToeboxblankBounds {
    const val LENGTH_MIN = 120.0
    const val LENGTH_MAX = 320.0
    const val WIDTH_MIN = 50.0
    const val WIDTH_MAX = 140.0
    const val GIRTH_MIN = 150.0
    const val GIRTH_MAX = 380.0
}
