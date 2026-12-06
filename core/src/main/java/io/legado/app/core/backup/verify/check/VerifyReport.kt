package io.legado.app.core.backup.verify.check

import io.legado.app.core.backup.verify.hash.DigestCalc

/**
 * 人类可读报告行生成（中文）；纯文本，不碰文件、不读时钟。
 *
 * 为什么报告与裁决分离：裁决层只给结构化结论，展示措辞集中在本件；换语种 / 换排版
 * 不改裁决规则。报告行只做汇总与失败明细，成功条目不逐条展开。
 */
object VerifyReport {

    private const val LABEL_EMPTY = "空清单"
    private const val LABEL_ALL_PASS = "全通过"
    private const val LABEL_ALL_FAIL = "全失败"
    private const val LABEL_PARTIAL = "部分失败"

    /**
     * 生成报告行：首行结论，次行汇总，其后逐条失败明细。
     * 空清单返回两行（结论 + 汇总），不列明细。
     */
    fun lines(result: VerifyResult): List<String> {
        val state = result.state()
        val header = "校验结论：${stateLabel(state)}"
        val summary = "共 ${result.items.size} 条，通过 ${result.passedCount()}，失败 ${result.failedCount()}"
        val detail = result.failures().map { item ->
            val expected = DigestCalc.toHex(item.expected).ifEmpty { "无" }
            val actual = DigestCalc.toHex(item.actual).ifEmpty { "无" }
            "· ${item.path}：${verdictLabel(item.verdict)}（期望 $expected，实际 $actual）"
        }
        return listOf(header, summary) + detail
    }

    private fun stateLabel(state: BatchState): String = when (state) {
        BatchState.EMPTY -> LABEL_EMPTY
        BatchState.ALL_PASS -> LABEL_ALL_PASS
        BatchState.ALL_FAIL -> LABEL_ALL_FAIL
        BatchState.PARTIAL_FAIL -> LABEL_PARTIAL
    }

    private fun verdictLabel(verdict: Verdict): String = when (verdict) {
        Verdict.MATCH -> "一致"
        Verdict.MISMATCH -> "摘要不符"
        Verdict.MISSING -> "条目缺失"
        Verdict.UNCHECKED -> "未校验"
    }
}
