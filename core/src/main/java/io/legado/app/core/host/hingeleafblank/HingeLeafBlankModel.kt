package io.legado.app.core.host.hingeleafblank

/**
 * 绕开木作—六种兜底数据模型。
 * 口径：空箱体、零板厚、负箱长、参数全 NaN、极巨、极微六种输入各返回确定对象；
 * 禁止 null、禁止抛异常，模型只承载分类与归一化后的数值。
 */

/** 兜底类别枚举：合法直通在前，六种异常口径逐一列名，便于报表按类归类。 */
enum class HingeLeafBlankCategory {
    /** 合法输入：参数在区间内，原样通过。 */
    VALID,

    /** 空箱体：长/宽/高/板厚全为零，无实体可量。 */
    EMPTY,

    /** 零板厚：三边为正但板厚为零，结构不成立。 */
    ZERO_THICKNESS,

    /** 负箱长：长为负，下料方向无法确定。 */
    NEGATIVE_LENGTH,

    /** 参数全 NaN：四项全为非数值，无法取任何几何口径。 */
    ALL_NAN,

    /** 极巨：任一维超上限。 */
    OVERSIZE,

    /** 极微：任一维低于下限。 */
    UNDERSIZE
}

/** 兜底输入：原始四值；分类与归一化由 Host 完成。 */
data class HingeLeafBlankInput(
    val length: Double,
    val width: Double,
    val height: Double,
    val thickness: Double
)

/**
 * 兜底结果。
 * normalized* 字段永远是有限数值；clamped 标记是否经过钳制或回填默认值。
 */
data class HingeLeafBlankResult(
    val ok: Boolean,
    val category: HingeLeafBlankCategory,
    val errorCode: Int,
    val message: String,
    val normalizedLength: Double,
    val normalizedWidth: Double,
    val normalizedHeight: Double,
    val normalizedThickness: Double,
    val clamped: Boolean
) {
    companion object {
        /** 错误码 0：合法直通。 */
        const val OK = 0
        /** 错误码 1：空箱体。 */
        const val ERR_EMPTY = 1
        /** 错误码 2：零板厚。 */
        const val ERR_ZERO_THICKNESS = 2
        /** 错误码 3：负箱长。 */
        const val ERR_NEGATIVE_LENGTH = 3
        /** 错误码 4：参数全 NaN。 */
        const val ERR_ALL_NAN = 4
        /** 错误码 5：极巨超上限。 */
        const val ERR_OVERSIZE = 5
        /** 错误码 6：极微低于下限。 */
        const val ERR_UNDERSIZE = 6
    }
}

/** 兜底汇总口径：各类别条数、回填成功率与样本总数。 */
data class HingeLeafBlankSummary(
    val sampleCount: Int,
    val validCount: Int,
    val recoveredCount: Int,
    val categoryCounts: Map<HingeLeafBlankCategory, Int>
)
