package io.legado.app.core.kinsoku.rule

/**
 * 中文排版默认禁则：依据中文行尾行首禁用标点习惯提供初始集合，可被主题/用户规则覆盖合并。
 */
object RuleDefaults {

    /** 中文默认禁则：行首不可接闭标点/省略号/破折号，行尾不可滞留开括号。 */
    fun cjk(): KinsokuRule {
        val noLineStart = setOf(
            '，'.code, // 逗号：不可顶到下一行行首
            '。'.code, // 句号：同上
            '！'.code, // 感叹号：同上
            '？'.code, // 问号：同上
            '：'.code, // 冒号：同上
            '；'.code, // 分号：同上
            '、'.code, // 顿号：同上
            '）'.code, // 右括号：不可脱离配对出现在行首
            '」'.code, // 右引号：同上
            '』'.code, // 双右引号：同上
            '】'.code, // 右书名括号：同上
            '》'.code, // 右书名号：同上
            '…'.code, // 省略号：不可从行首起排
            '—'.code  // 破折号：不可从行首起排
        )
        val noLineEnd = setOf(
            '（'.code, // 左括号：不可留在上一行行尾
            '「'.code, // 左引号：同上
            '『'.code, // 双左引号：同上
            '【'.code, // 左书名括号：同上
            '《'.code  // 左书名号：同上
        )
        return KinsokuRule(noLineStart, noLineEnd)
    }
}
