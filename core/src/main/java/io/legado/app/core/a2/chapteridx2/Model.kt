package io.legado.app.core.a2.chapteridx2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 正常入表 / 正常定位，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：原始标题空白，按章序补位「第 N 章」。
 * - [CLAMPED] 越界钳制态：章节偏移为负或超出全文长度，夹回合法端点。
 * - [INVALID] 非法输入态：偏移早于上一条（顺序反转）；非法条目保留留痕，不参与强结论。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 待入表的原始章节。
 *
 * @param title 原始标题；null 或空白走缺失补位
 * @param offset 章节在全文中的半开起点（字符下标口径由上层定）
 */
data class RawChapter2(val title: String?, val offset: Int)

/**
 * 入表后的章节条目：标题已补位、偏移已钳制，标记位保留原始问题结论。
 *
 * @param index 章顺序号（0 起，沿用入表顺序）
 * @param title 补位 / 清洗后的标题
 * @param offset 钳制后的半开起点
 * @param mark 三态标记
 */
data class ChapterEntry2(
    val index: Int,
    val title: String,
    val offset: Int,
    val mark: Mark2,
)

/**
 * 消歧命中回执。
 *
 * @param entry 命中条目
 * @param ordinal 同名内序号（0 起；独标题恒为 0）
 * @param total 同名条目总数（独标题恒为 1）
 * @param mark 沿用条目三态标记
 */
data class ChapterHit2(
    val entry: ChapterEntry2,
    val ordinal: Int,
    val total: Int,
    val mark: Mark2,
)

/**
 * 章节偏移表：条目保持入表顺序，重复标题分组为只读载体。
 *
 * @param entries 全部条目（含补位 / 钳制 / 反转留痕条目）
 * @param duplicates 归一化标题 -> 同名条目列表，仅收录 size > 1 的组
 */
data class ChapterTable2(
    val entries: List<ChapterEntry2>,
    val duplicates: Map<String, List<ChapterEntry2>>,
)
