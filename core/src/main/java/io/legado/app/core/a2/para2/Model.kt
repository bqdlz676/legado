package io.legado.app.core.a2.para2

/**
 * 段落归一内核（para2）辅助件：三态标记、缩进归类、行 / 块 / 归一回执。
 *
 * 本包自声明，不跨包引用，不 import 既有 a2 任何包。
 */
enum class ParaMark2 {

    /** 段落归一干净利落，无推定、钳制、非法情形。 */
    PLAIN,

    /** 兜底推定态：缩进形态不一致只能按混合口径推定，或软换行归并走启发式兜底。 */
    ASSUMED,

    /** 越界钳制态：归一块数超出安全上限，尾部块被钳制丢弃。 */
    CLAMPED,

    /** 非法输入态：源串为空或纯空白，本轮不产出可用段落。 */
    INVALID,
}

/**
 * 段落缩进形态。
 *
 * - [NONE] 各行首均无空白缩进。
 * - [FIRST_LINE] 首行有首行缩进，其余行顶格。
 * - [HANGING] 首行顶格，其余行悬挂缩进。
 * - [MIXED] 各行缩进规则不一致，只能按混合形态留痕。
 */
enum class IndentKind2 { NONE, FIRST_LINE, HANGING, MIXED }

/**
 * 归一行（不可变）。
 *
 * @param text 本行去首尾空白后的内容
 * @param rawStart 在原串的起始下标（含）
 * @param rawEnd 在原串的结束下标（不含）
 * @param leadingWhitespace 行首空白字符个数（空格 / 制表符各计 1）
 * @param softBreak 本行是否作为段内软换行接续上一行；首行恒为 false
 */
data class ParaLine2(
    val text: String,
    val rawStart: Int,
    val rawEnd: Int,
    val leadingWhitespace: Int,
    val softBreak: Boolean,
)

/**
 * 归一后段落块（不可变）。
 *
 * @param ordinal 块序（0 起）
 * @param text 块内各行以 \n 连接的归一文本
 * @param lines 块内行序列
 * @param indent 缩进形态判定
 */
data class ParaBlock2(
    val ordinal: Int,
    val text: String,
    val lines: List<ParaLine2>,
    val indent: IndentKind2,
)

/**
 * 一趟段落归一回执（不可变）。
 *
 * @param blocks 归一后段落块序列；非法回执为空表
 * @param mark 回执总态：INVALID > CLAMPED > ASSUMED > PLAIN
 * @param blankMerged 被合并的多余空行数（空行总数减去块间分隔空行；含段尾收拢空行）
 * @param softWrapCount 段内软换行接续条数
 */
data class ParaReport2(
    val blocks: List<ParaBlock2>,
    val mark: ParaMark2,
    val blankMerged: Int,
    val softWrapCount: Int,
)
