package io.legado.app.core.sourcetpl.tplcheck

/**
 * 校验报告：问题清单 + 总体结论（不可变）。
 *
 * @param issues 问题列表，按原文位置升序；无问题时为空表
 */
data class CheckReport(
    val issues: List<CheckIssue>,
) {
    /** 是否通过校验：无任何问题即通过。 */
    val ok: Boolean get() = issues.isEmpty()

    /** 问题总数。 */
    val issueCount: Int get() = issues.size

    /** 按类别取问题；测试与上层分组提示用。 */
    fun byKind(kind: CheckIssueKind): List<CheckIssue> = issues.filter { it.kind == kind }

    /** 摘要一句话：无问题给通过结论，有问题给「N 处问题」概览。 */
    val summary: String
        get() = if (ok) "模板校验通过" else "模板存在 ${issues.size} 处问题"
}
