package io.legado.app.core.text.layout.qa

/**
 * 问题级别。
 *
 * 为什么分两级：FIXABLE 可由排版层调行位 / 字距修复（回拉、前推、压缩字距）；
 * FATAL 排版位置调整救不回来，须回原文核校或人工裁决（标点硬规、开引号悬空）。
 */
enum class Severity { FIXABLE, FATAL }

/**
 * 问题类型；[label] 供报告聚合展示，不参与裁决。
 */
enum class IssueType(val label: String) {
    /** 段首行落在页末。 */
    ORPHAN_LINE("段首落页末·孤行"),

    /** 段末行落在页首。 */
    WIDOW_LINE("段末落页首·孤行"),

    /** 一行只挂一个正文字。 */
    SINGLE_CHAR("孤字成行"),

    /** 行尾剩余空白过小。 */
    CROWDED("行尾挤"),

    /** 行内字距被拉过大。 */
    LOOSE("行内松"),

    /** 标点连续叠用。 */
    PUNCT_REPEAT("标点叠用"),

    /** 行首出现禁则标点。 */
    PUNCT_LINE_START("行首禁则标点"),

    /** 行尾出现开标点 / 前引号。 */
    OPEN_QUOTE_LINE_END("行尾开引号"),
}

/**
 * 单条质检问题。
 *
 * @property type 问题类型。
 * @property pageIndex 所在页码（章内从 0 起）。
 * @property lineIndex 页内行号（从 0 起）。
 * @property severity 可排版自修还是须回原文 / 人工。
 * @property message 问题描述。
 * @property suggestion 修法建议；无可执行修法时为 null。
 */
data class QaIssue(
    val type: IssueType,
    val pageIndex: Int,
    val lineIndex: Int,
    val severity: Severity,
    val message: String,
    val suggestion: String?,
)

/**
 * 质检报告：问题按类型聚合、按页码 / 行号排序，给 fixable / fatal 分级与总数。
 *
 * 空输入给「无问题」报告（[total] = 0），不给 null：上游消费方不必再判空，
 * 空报告与有问题报告走同一条渲染分支。
 */
data class QaReport(
    val issues: List<QaIssue>,
) {

    /** 问题实数总数。 */
    val total: Int get() = issues.size

    /** 可排版自修的问题数。 */
    val fixableCount: Int get() = issues.count { it.severity == Severity.FIXABLE }

    /** 须回原文 / 人工裁决的问题数。 */
    val fatalCount: Int get() = issues.count { it.severity == Severity.FATAL }

    /** 按类型聚合：类型 → 该类问题（已随全表排序）。 */
    val byType: Map<IssueType, List<QaIssue>> get() = issues.groupBy { it.type }

    /** 是否零问题。 */
    val isClean: Boolean get() = issues.isEmpty()

    /** 人读结论：零问题给「无问题」，不回 null；有问题带实数条数。 */
    val message: String get() = if (isClean) "无问题" else "存在 $total 条问题"

    companion object {

        /** 空输入：无问题报告。 */
        fun empty(): QaReport = QaReport(emptyList())

        /**
         * 聚合入口：收集检出结果，按页码 → 行号 → 类型排序，分级计数。
         * 排序口径固定：先页后行，同页同行按类型序号，保证报告逐次稳定可比对。
         */
        fun build(issues: List<QaIssue>): QaReport {
            val sorted = issues.sortedWith(
                compareBy({ it.pageIndex }, { it.lineIndex }, { it.type.ordinal }),
            )
            return QaReport(sorted)
        }

        /**
         * 一站式质检：喂入行模型与阈值，跑全部三类检出器并聚合。
         *
         * @param lines 待检行（分页完成后的成品行，段首段尾 / 页首页尾标记已由分页层算定）。
         * @param crowdingPolicy 挤 / 松阈值。
         * @param charWidth 参考字宽（正文标准字号字宽），折算平均字距用。
         * @param punctPolicy 标点检出阈值。
         */
        fun run(
            lines: List<QaLine>,
            crowdingPolicy: CrowdingCheck.Policy,
            charWidth: Float,
            punctPolicy: PunctCheck.Policy = PunctCheck.Policy(),
        ): QaReport {
            if (lines.isEmpty()) return empty()
            val all = WidowOrphan.check(lines) +
                CrowdingCheck.checkIssues(lines, crowdingPolicy, charWidth) +
                PunctCheck.check(lines, punctPolicy)
            return build(all)
        }
    }
}
