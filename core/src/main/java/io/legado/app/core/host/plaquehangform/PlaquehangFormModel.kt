package io.legado.app.core.host.plaquehangform

/**
 * 匾面形制模块：只做匾额工艺注记，不承接阅读器排版以外的任何渲染职责。
 * 本文件只承载数据结构、常量口径与错误码，计算逻辑放在 Host，统计放在 Stats。
 */

/** 形制校验与计算所用的固定口径集中在此，便于后续按流派匾额调整而不必散落到各处。 */
object PlaquehangFormSpec {
    /** 左右耳留白占匾长比例：传统匾额两侧需留题款与印章位，故按长向取 8%。 */
    const val SIDE_MARGIN_RATIO = 0.08

    /** 上下天地头留白占匾高比例：竖向留白要比左右略宽，压住字形不致飘出匾边，取 10%。 */
    const val TOP_MARGIN_RATIO = 0.10

    /** 字间通气总量占内宽比例：字与字之间需留透气缝，过密则牌匾显挤，取 6%。 */
    const val GAP_TOTAL_RATIO = 0.06

    /** 贴金冗余系数：贴金工艺存在搭边与折损，金箔面积需在字面与素面之上再放 15%。 */
    const val LEAF_LOSS_FACTOR = 1.15

    /** 匾长上限（厘米）：超出视为形制越界，避免极巨输入撑爆下游面积计算。 */
    const val MAX_LENGTH = 600.0

    /** 匾长下限（厘米）：低于此值视为料不足匾，属非法形制。 */
    const val MIN_LENGTH = 1.0

    /** 匾高下限（厘米）：高度方向同理，低于此值无法成匾。 */
    const val MIN_HEIGHT = 1.0

    /** 错误码：形制合法。 */
    const val CODE_OK = 0

    /** 错误码：匾长非有限值（NaN 或无穷），不允许进入几何计算。 */
    const val CODE_NON_FINITE = 1

    /** 错误码：匾长非正或低于下限。 */
    const val CODE_LENGTH_INVALID = 2

    /** 错误码：匾高非正或低于下限。 */
    const val CODE_HEIGHT_INVALID = 3

    /** 错误码：字数非法（小于等于 0）。 */
    const val CODE_CHAR_COUNT_INVALID = 4

    /** 错误码：匾长超出上限，属极巨形制。 */
    const val CODE_OVERSIZE = 5
}

/** 布字松紧分级：按字面利用率划分，供排样时决定是否缩字或加宽匾身。 */
enum class Tightness {
    /** 偏松：利用率低，字面留白多。 */
    LOOSE,

    /** 适中：利用率落在常规区间。 */
    FIT,

    /** 偏紧：利用率高，字框拥挤。 */
    TIGHT
}

/** 单行布字规划：记录一行容纳的字数与该行可用宽，多行匾据此分行。 */
data class RowPlan(
    val rowIndex: Int,
    val charCount: Int,
    val rowWidth: Double
)

/**
 * 一条匾面形制注记。
 * 所有几何字段在非法入参时回退为 0，错误码与说明文字保留，禁止以 null 或抛异常向上传递。
 */
data class PlaquehangFormModel(
    /** 原始匾长（厘米），原样留存便于回源核对。 */
    val length: Double,
    /** 原始匾高（厘米），原样留存便于回源核对。 */
    val height: Double,
    /** 原始字数，原样留存。 */
    val charCount: Int,
    /** 左右耳留白宽度（厘米），非法时为 0。 */
    val sideMargin: Double,
    /** 上下天地头留白高度（厘米），非法时为 0。 */
    val topMargin: Double,
    /** 扣除左右留白后的内宽（厘米）。 */
    val innerWidth: Double,
    /** 扣除上下留白后的内高（厘米）。 */
    val innerHeight: Double,
    /** 相邻两字之间的间距（厘米）；单字时间距为 0。 */
    val charGap: Double,
    /** 单字可用方框边长（厘米），取可用宽与可用高的较小值，保证字形不被拉长压扁。 */
    val charBox: Double,
    /** 需备金箔面积（平方厘米），含素面与贴金损耗冗余。 */
    val goldArea: Double,
    /** 字面总面积占内幅面积比例，用于判断布字松紧。 */
    val utilization: Double,
    /** 形制错误码，0 表示合法。 */
    val errorCode: Int,
    /** 人类可读的判定说明，合法时描述形制要点，非法时说明越界原因。 */
    val message: String
) {
    /** 便捷判定：本条注记是否通过形制校验。 */
    val isValid: Boolean
        get() = errorCode == PlaquehangFormSpec.CODE_OK

    /** 工厂：构造一条非法注记，几何字段全部回零，避免下游拿到半成品尺寸。 */
    companion object {
        fun invalid(length: Double, height: Double, charCount: Int, errorCode: Int, message: String): PlaquehangFormModel {
            return PlaquehangFormModel(
                length = length,
                height = height,
                charCount = charCount,
                sideMargin = 0.0,
                topMargin = 0.0,
                innerWidth = 0.0,
                innerHeight = 0.0,
                charGap = 0.0,
                charBox = 0.0,
                goldArea = 0.0,
                utilization = 0.0,
                errorCode = errorCode,
                message = message
            )
        }
    }
}
