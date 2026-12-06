package io.legado.app.core.novelty.curio.name

/**
 * 规范化器物名记录与决策回执（不可变纯数据；不持线程、不碰 IO）。
 *
 * 为什么单独成件：记录形态与决策分支是跨层契约，清洗件 / 校验件 / 门面件共用同一套类型，
 * 分散到各件会重复声明导致口径漂移。本件只承载数据，不含规则。
 */

/**
 * 通过校验的规范名记录。
 *
 * @param raw 调用方传入的原始串（未清洗，留痕回源用）。
 * @param cleaned 折叠后的规范字形串（与 [canonical] 同值，便于上层直读）。
 * @param canonical 归并主键：后续别称聚类、分类挂接都按它对齐，不许另起派生键。
 * @param trace 折叠步骤留痕：仅记录发生过动作的步骤，形如「全角折半角 ×1」，空输入不落痕。
 * @param stats 各步剔除 / 折叠计数，与 [NameCleaner.fold] 回执同型。
 */
data class CanonicalName(
    val raw: String,
    val cleaned: String,
    val canonical: String,
    val trace: List<String>,
    val stats: NameCleaner.FoldResult,
)

/**
 * 规范化决策封闭结果：通过 / 空名 / 过短 / 过长 / 非法符号五态。
 *
 * 为什么 sealed：非法入参不许抛给上层，也不许返 `null`；上层按分支穷尽，
 * 未通过各态均带原因串，供接线层落错误态文案而不是空白态。
 */
sealed class NameDecision {

    /** 通过：规范名见 [record]。 */
    data class Accepted(val record: CanonicalName) : NameDecision()

    /** 空名：原文为空，或去空白 / 标点后为空；不产规范名。 */
    data class Empty(val reason: String) : NameDecision()

    /** 过短：规范串短于下限；带清洗后串便于上层查看。 */
    data class TooShort(val cleaned: String, val reason: String) : NameDecision()

    /** 过长：规范串长于上限；不静默截断，带清洗后串与长度供上层改名 / 拒录。 */
    data class TooLong(val cleaned: String, val reason: String) : NameDecision()

    /** 非法符号：规范串残留非字母 / 数字字符；带清洗后串供定位。 */
    data class IllegalSymbol(val cleaned: String, val reason: String) : NameDecision()
}
