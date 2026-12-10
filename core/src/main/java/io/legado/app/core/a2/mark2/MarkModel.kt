package io.legado.app.core.a2.mark2

/**
 * 行级轻标记种类（包内自声明，不跨包引用）。
 */
enum class LineKind2 {
    /** 普通正文行 */
    PLAIN,

    /** 行首等级标题标记 */
    HEADING,

    /** 无序列表项 */
    UL_ITEM,

    /** 有序列表项 */
    OL_ITEM,

    /** 引用块行 */
    QUOTE,

    /** 转义行：行首标记被反斜杠转义，按普通文本处理 */
    ESCAPED,
}

/**
 * 标记解析三态标记（包内自声明）。
 *
 * - [PLAIN] 正常：行内标记规范识别，无需启发式或钳制。
 * - [ASSUMED] 推定：全角字形（＃ / ＞ 等）按半角等价标记归入，语境可复核。
 * - [CLAMPED] 钳制：等级越界（标题超过六级）被钳到上限。
 * - [INVALID] 非法：标记残缺（如标记后缺空格），本行不进入标记排版。
 */
enum class MarkMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单行解析结果。
 *
 * @param kind 行级标记种类
 * @param level 标题等级 1..6；非标题行为 0
 * @param orderedIndex 有序列表序号；非有序列表项为 null
 * @param text 剥离标记后的行文本
 * @param escaped 是否含被转义的行首标记
 * @param mark 三态标记
 */
data class MarkLine2(
    val kind: LineKind2,
    val level: Int,
    val orderedIndex: Int?,
    val text: String,
    val escaped: Boolean,
    val mark: MarkMark2,
)

/**
 * 多行标记块解析回执。
 *
 * @param lines 逐行解析结果，保序
 * @param invalidCount 非法标记行数
 * @param mark 整块汇总三态：任一非法即 INVALID，否则按钳制 / 推定 / 正常降级
 */
data class MarkBlock2(
    val lines: List<MarkLine2>,
    val invalidCount: Int,
    val mark: MarkMark2,
)
