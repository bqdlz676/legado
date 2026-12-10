package io.legado.app.core.host.woodblockform

/**
 * 版式形制（雕版 form）数据模型。
 * 口径：输入版框高宽、行数、每行字数，推出单字格、可容字数与天头地脚余量。
 * 全部为纯 JVM 不可变值，不依赖平台类型，便于单测复算与跨包搬运。
 */

/** 错误码常量集中定义：0 正常，1–5 分别定位到具体非法入参，避免上游只能拿到笼统失败。 */
object WoodblockFormCode {
    /** 核算通过，余量与字格均可直接使用。 */
    const val OK = 0

    /** 版框高非法：NaN、无穷大或非正值；高是行格排布的分母来源，不能为零或负。 */
    const val BAD_HEIGHT = 1

    /** 版框宽非法：NaN、无穷大或非正值；宽是字格宽的分母来源，不能为零或负。 */
    const val BAD_WIDTH = 2

    /** 行数非法：零或负数；行数为零意味着版片无格，属形制事故而非可排版面。 */
    const val BAD_ROWS = 3

    /** 每行字数非法：零或负数；与版宽相除时会触发除零，必须先行拦截。 */
    const val BAD_CHARS = 4

    /** 高向越界：方形字格排成的文本总高超过版框高，行格压到边栏之外。 */
    const val HEIGHT_OVERFLOW = 5
}

/** 形制输入：版框高与宽（单位：分，沿用雕版营造尺口径），rows 为行数，charsPerLine 为每行字数。 */
data class WoodblockFormSpec(
    val frameHeight: Double,
    val frameWidth: Double,
    val rowCount: Int,
    val charsPerLine: Int
)

/** 单字格：宽向由版宽除以每行列字定，高向取方形（雕版字为方块，长格会挤竖排）。 */
data class WoodblockFormCell(
    val cellWidth: Double,
    val cellHeight: Double,
    val cellArea: Double
)

/** 两版对比结果：差值均为 a 减 b，正值表示 a 侧更大，供选版与改版参考。 */
data class WoodblockFormCompare(
    val capacityDelta: Int,
    val cellWidthDelta: Double,
    val cellHeightDelta: Double,
    val topMarginDelta: Double,
    val blankRatioDelta: Double,
    val aMoreCapable: Boolean
)

/**
 * 形制核算结果。
 * errorCode 非 0 时各几何量取安全零值而不是 null，调用方判 valid 即可，不需要做空判断。
 */
data class WoodblockFormResult(
    val valid: Boolean,
    val errorCode: Int,
    val message: String,
    val frameHeight: Double,
    val frameWidth: Double,
    val rowCount: Int,
    val charsPerLine: Int,
    val cell: WoodblockFormCell,
    val capacity: Int,
    val textBlockHeight: Double,
    val topMargin: Double,
    val bottomMargin: Double,
    val leftoverHeight: Double,
    val frameArea: Double,
    val occupiedArea: Double,
    val blankRatio: Double
)
