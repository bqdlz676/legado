package io.legado.app.core.a2.hier2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：编号体例识别、层级落位均无兜底情形。
 * - [ASSUMED] 推定：重复编号留待上层复核；体例宽松匹配按上下文推定。
 * - [CLAMPED] 钳制：层级跳级被压回上一层级 +1， repaired 留痕。
 * - [INVALID] 非法：行首无任何可识别编号体例。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 编号体例。
 *
 * [ARABIC_DOT] 阿拉伯点分：1.1 / 1.1.1；[CHINESE_DUN] 中文顿号：一、；
 * [PAREN_CHINESE] 括号中文：（一）/(一)；[CIRCLED] 带圈数字：③；
 * [ROMAN] 罗马数字：IV.；[NONE] 无体例。
 */
enum class HierKind2 { ARABIC_DOT, CHINESE_DUN, PAREN_CHINESE, CIRCLED, ROMAN, NONE }

/**
 * 归一后的层级节点回执（只读）。
 *
 * @param raw 行首编号原文
 * @param kind 编号体例
 * @param level 归一后的层级（1 起；跳级已钳制）
 * @param sequence 编号序列；点分编号逐级展开，单体例为单元素序列
 * @param label 编号之后的标题文本
 * @param duplicate 与前文同体例同序列的重复编号
 * @param repaired 层级跳级是否被修补钳制
 * @param mark 三态标记
 */
data class HierNode2(
    val raw: String,
    val kind: HierKind2,
    val level: Int,
    val sequence: List<Int>,
    val label: String,
    val duplicate: Boolean,
    val repaired: Boolean,
    val mark: Mark2,
)
