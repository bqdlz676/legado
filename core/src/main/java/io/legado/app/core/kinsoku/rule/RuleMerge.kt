package io.legado.app.core.kinsoku.rule

/**
 * 禁则合并：主题规则与用户规则叠加时使用，只做并集，不剔除任何一方的原规则。
 */
object RuleMerge {

    /** 合并两套禁则：行首、行尾集合分别取并集；任一来源禁止的位置合并后仍禁止。 */
    fun merge(a: KinsokuRule, b: KinsokuRule): KinsokuRule =
        KinsokuRule(a.noLineStart + b.noLineStart, a.noLineEnd + b.noLineEnd)
}
