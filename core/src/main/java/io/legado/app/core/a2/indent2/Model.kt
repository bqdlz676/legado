package io.legado.app.core.a2.indent2

/**
 * indent2 辅助件：三态标记、缩进字形、行回执、缩进单位、行宽分布、整份分析回执。
 *
 * 本包自声明三态，不跨包引用；与既有 compute / text/layout 下的缩进实现并存作对照。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 缩进单位、层级、行宽均按正常口径命中，无推定 / 钳制 / 非法情形。
 * - [ASSUMED] 推定态：全空行无法定单位、空制表与空格混用、缩进宽度不能被单位整除。
 * - [CLAMPED] 钳制态：层级一次跳过多层被收回到上一层 +1；推断单位超出常见带被夹回标准档。
 * - [INVALID] 非法态：输入行表为空、单位非正；回执占位不进正式排版口径。
 */
enum class Indent2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 行首缩进字形：分别记空格数与制表符数，混用判定只看两者是否同时非零。
 *
 * @param spaces 行首连续空格数
 * @param tabs 行首连续制表符数
 */
data class Indent2Glyph2(val spaces: Int, val tabs: Int) {

    /** 缩进字形总数：空格与制表符各计一个缩进字形。 */
    val glyphCount: Int get() = spaces + tabs

    /** 是否空格与制表符混用。 */
    val mixed: Boolean get() = spaces > 0 && tabs > 0
}

/**
 * 单行缩进回执。
 *
 * @param index 行序号（0 起）
 * @param leading 行首缩进字形
 * @param raw 原始行文本（未裁剪）
 * @param level 修补后的层级（0 起；跳变行被收回）
 * @param mark 三态标记
 */
data class Indent2Line2(
    val index: Int,
    val leading: Indent2Glyph2,
    val raw: String,
    val level: Int,
    val mark: Indent2Probe2,
) {
    /** 是否混用空格与制表符。 */
    val mixed: Boolean get() = leading.mixed
}

/**
 * 推断出的缩进单位回执。
 *
 * @param unit 单位宽度（字形数）；制表口径为 1，空格口径为 gcd 值
 * @param basis 缩进基准：`' '` 空格、`'\t'` 制表符、`'?'` 未知 / 混用
 * @param mark 三态标记
 */
data class Indent2Unit2(
    val unit: Int,
    val basis: Char,
    val mark: Indent2Probe2,
)

/**
 * 行宽分布回执。
 *
 * @param lineCount 入账行数
 * @param maxWidth 最长行字符数
 * @param avgWidth 平均行字符数（总行宽 / 行数）
 * @param shortCount 短行：宽度 < [IndentKernel2.SHORT_LIMIT]
 * @param mediumCount 中行：宽度落在 [SHORT_LIMIT, LONG_LIMIT)
 * @param longCount 长行：宽度 >= [IndentKernel2.LONG_LIMIT]
 * @param buckets 四档直方：0–19 / 20–39 / 40–59 / 60+
 */
data class Indent2WidthDist2(
    val lineCount: Int,
    val maxWidth: Int,
    val avgWidth: Double,
    val shortCount: Int,
    val mediumCount: Int,
    val longCount: Int,
    val buckets: List<Int>,
)

/**
 * 整份缩进分析回执。
 *
 * @param lines 逐行缩进回执（顺序与入参一致）
 * @param unit 推断单位
 * @param width 行宽分布
 * @param mixedCount 混用空格 / 制表符的行数
 * @param repairedCount 层级跳变被修补的行数
 * @param mark 整份回执三态标记
 */
data class Indent2Report2(
    val lines: List<Indent2Line2>,
    val unit: Indent2Unit2,
    val width: Indent2WidthDist2,
    val mixedCount: Int,
    val repairedCount: Int,
    val mark: Indent2Probe2,
)
