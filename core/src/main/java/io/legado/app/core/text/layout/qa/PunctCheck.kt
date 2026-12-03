package io.legado.app.core.text.layout.qa

/**
 * 标点三类硬规检出：连续叠用、行首禁则、行尾开引号。
 *
 * 〔判定口径〕
 *  - 连续叠用：同一行内连写标点 ≥ [Policy.repeatThreshold] 个（默认三连）即检出；
 *    省略号 `……`、破折号 `——` 这类合法连写体为两字，不到阈值不误报。
 *  - 行首禁则：行首字符属闭标点 / 后引号 / 闭括号——前无所承，不得悬在一行开头。
 *  - 行尾开引号：行尾字符属开标点 / 前引号——后无所启，须与下文至少一字同线。
 *
 * 本件自带极小禁则表，不 import `linebreak` 包：质检层要能独立跑；禁则口径与排版
 * 避头尾一致但自管。若上游禁则扩充，两张表同步是已知交接点。
 */
object PunctCheck {

    /**
     * 叠用阈值注入位。
     *
     * 默认三连：叠写三个及以上标点才检出；两字合法连写体（省略号、破折号）不误报。
     */
    data class Policy(
        val repeatThreshold: Int = 3,
    )

    /** 行首禁则字符：闭标点、后引号、闭括号、连写体首字。 */
    private val LINE_START_FORBIDDEN: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '）', '」', '』', '〉', '》', '”', '’',
        '…', '—',
    )

    /** 行尾禁则字符：开标点、前引号、开括号。 */
    private val LINE_END_FORBIDDEN: Set<Char> = setOf(
        '（', '「', '『', '〈', '《', '“', '‘', '【', '〔',
    )

    /** 标点全集：叠用扫描只在这个集合内连写计数。 */
    private val PUNCT: Set<Char> = LINE_START_FORBIDDEN + LINE_END_FORBIDDEN

    /** 批量检出；返回问题清单，排序与聚合归 [QaReport]。 */
    fun check(lines: List<QaLine>, policy: Policy = Policy()): List<QaIssue> {
        val out = ArrayList<QaIssue>()
        for (line in lines) {
            val text = line.text
            if (text.isEmpty()) continue

            val first = text.first()
            if (first in LINE_START_FORBIDDEN) {
                out += QaIssue(
                    type = IssueType.PUNCT_LINE_START,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FATAL,
                    message = "行首出现禁则标点「$first」",
                    suggestion = "悬挂或上推一字：把禁则标点随前字同行，不悬在行首",
                )
            }

            val last = text.last()
            if (last in LINE_END_FORBIDDEN) {
                out += QaIssue(
                    type = IssueType.OPEN_QUOTE_LINE_END,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FATAL,
                    message = "行尾出现开标点 / 前引号「$last」",
                    suggestion = "回拉一行：把开标点后首个字拉回本行，开口不悬空",
                )
            }

            val run = maxPunctRun(text)
            if (run >= policy.repeatThreshold) {
                out += QaIssue(
                    type = IssueType.PUNCT_REPEAT,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FATAL,
                    message = "标点连续叠用 $run 个",
                    suggestion = "拆注或减号：核校原文，叠用标点按规范减到合法连写体",
                )
            }
        }
        return out
    }

    /** 一行内最长的连续标点连写长度；非标点字符断开计数。 */
    private fun maxPunctRun(text: String): Int {
        var best = 0
        var cur = 0
        for (c in text) {
            if (c in PUNCT) {
                cur += 1
                best = maxOf(best, cur)
            } else {
                cur = 0
            }
        }
        return best
    }
}
