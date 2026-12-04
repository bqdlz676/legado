package io.legado.app.core.text.layout.qa

/**
 * 行尾挤 / 行内松双向检出。
 *
 * 〔判定口径〕
 *  - 挤（crowded）：非段尾行的行尾剩余空白 [QaLine.trailingGap] 小于 [Policy.minTrailingGap]。
 *    段尾行本就允许留尾白，不参与挤判；空行不参与。修法：回拉一行（上行尾字收回本行）
 *    或压缩本行字距。
 *  - 松（loose）：行内平均字距超过 [Policy.maxCharSpacing]。平均字距 =
 *    （行宽合计 − 正文字数 × 参考字宽）/（字数 − 1）；字数 ≤1 无间隙可拉，不参与松判。
 *
 * 阈值由调用方注入：质检不替排版定死松紧线——字号、版心宽、中西混排比例不同，松紧线不同。
 * 宽单位与 [QaLine.widthSum] 一致，由上游折算后喂入。
 */
object CrowdingCheck {

    /** 松紧阈值注入位。 */
    data class Policy(
        /** 行尾剩余空白下限；小于它判挤。 */
        val minTrailingGap: Float,
        /** 行内平均字距上限；超过它判松。 */
        val maxCharSpacing: Float,
    )

    /** 逐行检出级别：通过 / 挤 / 松。 */
    enum class Level { NONE, CROWDED, LOOSE }

    /** 单行检出结果。 */
    data class Finding(
        val line: QaLine,
        val level: Level,
        val detail: String,
    )

    /**
     * 逐行裁决级别。单行入参即可用，供上游按行取 severity；批量结果走 [check]。
     */
    fun levelOf(line: QaLine, policy: Policy, charWidth: Float): Level {
        val crowded = !line.isParagraphEnd &&
            line.charCount > 0 &&
            line.trailingGap < policy.minTrailingGap
        if (crowded) return Level.CROWDED
        if (avgSpacing(line, charWidth) > policy.maxCharSpacing) return Level.LOOSE
        return Level.NONE
    }

    /** 批量逐行检出；只回非通过行。 */
    fun check(lines: List<QaLine>, policy: Policy, charWidth: Float): List<Finding> {
        val out = ArrayList<Finding>()
        for (line in lines) {
            when (val level = levelOf(line, policy, charWidth)) {
                Level.CROWDED -> out += Finding(
                    line,
                    level,
                    "行尾剩余空白过小（挤）：余 ${line.trailingGap}",
                )

                Level.LOOSE -> out += Finding(
                    line,
                    level,
                    "行内字距过大（松）：平均字距 ${avgSpacing(line, charWidth)}",
                )

                Level.NONE -> Unit
            }
        }
        return out
    }

    /** 批量检出并转成报告问题；供一站式聚合 [QaReport.run] 调用。 */
    fun checkIssues(lines: List<QaLine>, policy: Policy, charWidth: Float): List<QaIssue> =
        check(lines, policy, charWidth).map { finding ->
            when (finding.level) {
                Level.CROWDED -> QaIssue(
                    type = IssueType.CROWDED,
                    pageIndex = finding.line.pageIndex,
                    lineIndex = finding.line.lineIndex,
                    severity = Severity.FIXABLE,
                    message = finding.detail,
                    suggestion = "回拉一行或压缩字距：上行尾字收回本行，消除行尾拥挤",
                )

                Level.LOOSE -> QaIssue(
                    type = IssueType.LOOSE,
                    pageIndex = finding.line.pageIndex,
                    lineIndex = finding.line.lineIndex,
                    severity = Severity.FIXABLE,
                    message = finding.detail,
                    suggestion = "收紧字距：把拉伸余量均摊回间隙，消除行内空洞",
                )

                Level.NONE -> error("NONE 级结果不应进入问题清单")
            }
        }

    /** 行内平均字距；字数 ≤1 时无间隙可拉，记 0。 */
    private fun avgSpacing(line: QaLine, charWidth: Float): Float {
        val n = line.charCount
        if (n <= 1) return 0f
        val bodyWidth = n * charWidth
        return (line.widthSum - bodyWidth) / (n - 1)
    }
}
