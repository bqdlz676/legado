package io.legado.app.core.a2.align2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：分隔符识别、列宽对齐、跨行合并均无兜底情形。
 * - [ASSUMED] 推定：空单元格由上方同列内容继承填充；分隔符按多数行一致性推定。
 * - [CLAMPED] 钳制：列宽 / 跨行列数越界时夹回合法区间。
 * - [INVALID] 非法：空输入、无法识别分隔符、列结构整体不可用。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 对齐体例：左对齐 / 居中 / 右对齐。
 *
 * 为什么单列枚举：中文表格惯例左对齐文本、右对齐数字，上层按列体裁选择；
 * 混在布尔开关里无法表达居中一档。
 */
enum class AlignStyle2 { LEFT, CENTER, RIGHT }

/**
 * 候选分隔符体例。
 *
 * [TAB] 制表符；[COMMA] 逗号；[PIPE] 竖线；[SEMICOLON] 分号；
 * [MULTI_SPACE] 两个及以上空白；[NONE] 无可用分隔符。
 */
enum class DelimKind2 { TAB, COMMA, PIPE, SEMICOLON, MULTI_SPACE, NONE }

/**
 * 分隔符识别回执。
 *
 * @param kind 分隔符体例
 * @param delimiter 实际用于切分的字面量（正则或单字符）
 * @param consistency 一致性得分 0.0..1.0：字段数与众数一致的行占比
 * @param mark 三态标记
 */
data class DelimGuess2(
    val kind: DelimKind2,
    val delimiter: String,
    val consistency: Double,
    val mark: Mark2,
)

/**
 * 对齐后的单元格回执。
 *
 * @param text 单元格原文（未补空白；补宽由 [AlignTable2.columnWidths] 承载）
 * @param spanRows 跨行合并行数；1 表示不跨行
 * @param spanCols 跨列合并列数；1 表示不跨列
 * @param mark 三态标记
 */
data class AlignCell2(
    val text: String,
    val spanRows: Int,
    val spanCols: Int,
    val mark: Mark2,
)

/**
 * 对齐表格回执（只读）。
 *
 * @param rows 行 × 列单元格矩阵；已做空列裁剪与跨行合并
 * @param columnWidths 各列显示宽度（按 CJK 宽 2、ASCII 宽 1 计）
 * @param trimmedEmptyColumns 被裁剪的全空列数
 * @param mergedVertical 向上合并的跨行单元格个数
 * @param mark 三态标记
 */
data class AlignTable2(
    val rows: List<List<AlignCell2>>,
    val columnWidths: List<Int>,
    val trimmedEmptyColumns: Int,
    val mergedVertical: Int,
    val mark: Mark2,
)
