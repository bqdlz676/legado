package io.legado.app.core.source.merge

import io.legado.app.core.source.clean.ChapterText
import io.legado.app.core.source.rule.RuleExpr
import io.legado.app.core.source.rule.SelectorChain

/**
 * 书源健康度快照（纯数值，纯 JVM）。
 *
 * @param total 章节总数
 * @param degraded 规则链中降级为 [RuleExpr.Literal] 的步数（前缀识别失败 / 语法瑕疵）
 * @param empty 正文去空白后为空的章节数
 */
data class SourceHealth(val total: Int, val degraded: Int, val empty: Int) {

    companion object {
        /** 健康度单位元：无章节、无规则、无空章。 */
        val ZERO: SourceHealth = SourceHealth(0, 0, 0)
    }
}

/**
 * 由规则链与章节列表计算健康度。
 *
 * 〔口径〕
 * - 降级数 = 链中 [RuleExpr.Literal] 步骤个数；带前缀的合法形态不计入；
 * - 空章数 = 正文 [String.trim] 后为空串的章节个数；标题为空但正文非空不算空章；
 * - 规则链为空时降级数为 0。
 *
 * @param chain 解析后的规则链
 * @param chapters 规范化后的章节列表；本函数不修改入参
 */
fun healthOf(chain: SelectorChain, chapters: List<ChapterText>): SourceHealth {
    val degraded = chain.steps.count { it is RuleExpr.Literal }
    val empty = chapters.count { it.body.trim().isEmpty() }
    return SourceHealth(total = chapters.size, degraded = degraded, empty = empty)
}
