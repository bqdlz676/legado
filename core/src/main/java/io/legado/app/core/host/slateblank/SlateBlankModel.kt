package io.legado.app.core.host.slateblank

/**
 * 空态兜底模型：六种退化输入各自归入确定类别，返回固定兜底对象。
 *
 * 设计底线：任何输入都不许返回 null、不许抛异常；几何推算失败时
 * 回落到写死的保守载字档，上层拿不到数值也能继续走流程。
 */

/** 退化类别：code 与文案固定，VALID 为成形，其余六类各对应一种坏输入。 */
enum class BlankCategory(val code: Int, val label: String) {
    /** 成形：尺寸与字径都可推算。 */
    VALID(0, "成形"),

    /** 空简：简长简宽皆零，简身空白无物。 */
    EMPTY_SLIP(1, "空简"),

    /** 零字径：字径为零，无法定行距字距。 */
    ZERO_DIAMETER(2, "零字径"),

    /** 负宽：简宽为负，简身不成立。 */
    NEGATIVE_WIDTH(3, "负宽"),

    /** 全 NaN：三个尺寸皆非数，整批输入失录。 */
    ALL_NAN(4, "全NaN"),

    /** 极巨：尺寸超出实物量级，含无穷大。 */
    GIANT(5, "极巨"),

    /** 极微：尺寸小于可辨识量级。 */
    TINY(6, "极微");

    companion object {
        /** 按错误码反查类别；无匹配返回 null，由宿主兜底为 VALID 之外的安全档。 */
        fun fromCode(code: Int): BlankCategory? {
            return values().firstOrNull { it.code == code }
        }
    }
}

/** 兜底载字档：退化简一律按四行、每行八字、共三十二字占位。 */
object BlankFallback {
    /** 兜底行数。 */
    const val ROWS = 4

    /** 兜底每行字数。 */
    const val CHARS_PER_ROW = 8

    /** 兜底总载字：行数乘每行字数，写死不重算。 */
    const val TOTAL = ROWS * CHARS_PER_ROW

    /** 极巨上限：百米级，超过即按越界。 */
    const val MAX_CM = 100000.0

    /** 极微下限：微米级，低于即按越界。 */
    const val MIN_CM = 1.0E-6
}

/** 兜底报告：类别、原始三元尺寸、兜底载字三段、说明文案，全部非空。 */
data class BlankReport(
    val category: BlankCategory,
    val lengthCm: Double,
    val widthCm: Double,
    val diameterCm: Double,
    val fallbackRows: Int,
    val fallbackCharsPerRow: Int,
    val fallbackTotal: Int,
    val message: String
) {
    /** 成形判据：仅 VALID 计入有效批次。 */
    val isValid: Boolean
        get() = category == BlankCategory.VALID

    /** 退化判据：六类坏输入皆为退化，需走兜底占位。 */
    val isDegenerate: Boolean
        get() = category != BlankCategory.VALID

    /** 兜底档是否为写死默认值：退化简恒为真，成形按估算值。 */
    val fallbackIsDefault: Boolean
        get() = fallbackRows == BlankFallback.ROWS &&
            fallbackCharsPerRow == BlankFallback.CHARS_PER_ROW &&
            fallbackTotal == BlankFallback.TOTAL

    /** 尺寸串：非有限数标“非数”，否则保留原值，供日志回查。 */
    val dimensionSummary: String
        get() = "长${safe(lengthCm)} 宽${safe(widthCm)} 径${safe(diameterCm)}"

    /** 单值安全文案：NaN/Inf 不直接落字符串。 */
    private fun safe(value: Double): String {
        return if (value.isNaN() || value.isInfinite()) "非数" else value.toString()
    }
}
